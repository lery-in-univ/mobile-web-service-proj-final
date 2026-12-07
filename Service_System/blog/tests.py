import io
import shutil
import tempfile

from django.contrib.auth import get_user_model
from django.core.files.uploadedfile import SimpleUploadedFile
from django.test import TestCase, override_settings
from django.urls import reverse
from django.utils import timezone
from rest_framework import status
from rest_framework.authtoken.models import Token
from rest_framework.test import APITestCase
from PIL import Image

from .models import Post, UnattendedItem


class PostModelTests(TestCase):
    def setUp(self):
        self.user = get_user_model().objects.create_user(username='admin', password='1234')
        self.post = Post.objects.create(author=self.user, title='첫 번째 게시글', text='게시글 본문')

    def test_publish(self):
        self.post.publish()
        published_post = Post.objects.get(pk=self.post.pk)

        self.assertIsNotNone(published_post.published_date)

    def test_str(self):
        self.assertEqual(str(self.post), self.post.title)


class PostAPITests(APITestCase):
    def setUp(self):
        self.user = get_user_model().objects.create_user(username='admin', password='1234')
        self.token = Token.objects.create(user=self.user)
        self.client.credentials(HTTP_AUTHORIZATION=f'Token {self.token.key}')

        self.post = Post.objects.create(author=self.user, title='첫 번째 게시글', text='게시글 본문')
        self.list_url = reverse('post-list')
        self.detail_url = reverse('post-detail', args=[self.post.pk])

    def test_list_posts(self):
        self.client.credentials()
        response = self.client.get(self.list_url)
        
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data['count'], 1)
        self.assertEqual(len(response.data['results']), 1)

    def test_retrieve_post(self):
        self.client.credentials()
        response = self.client.get(self.detail_url)

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data['author'], self.user.pk)
        self.assertEqual(response.data['title'], self.post.title)
        self.assertEqual(response.data['text'], self.post.text)

    def test_create_post(self):
        payload = {
            'author': self.user.pk,
            'title': '새 게시글',
            'text': '새 게시글 본문',
        }
        response = self.client.post(self.list_url, payload, format='json')

        # 포스트들 중에서 방금 생성한 거 찾기
        created_post = None
        for post in Post.objects.all():
            if post.pk != self.post.pk:
                created_post = post
                break

        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(Post.objects.count(), 2)
        self.assertEqual(created_post.author, self.user)
        self.assertEqual(created_post.title, payload['title'])
        self.assertEqual(created_post.text, payload['text'])

    def test_update_post(self):
        payload = {'title': '수정한 제목', 'text': '수정한 본문'}

        response = self.client.patch(self.detail_url, payload, format='json')

        # 새로 조회해서 수정된 정보 반영된 객체 다시 불러옴
        updated_post = Post.objects.get(pk=self.post.pk)

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(updated_post.title, payload['title'])
        self.assertEqual(updated_post.text, payload['text'])
        self.assertEqual(response.data['title'], payload['title'])
        self.assertEqual(response.data['text'], payload['text'])
        self.assertEqual(updated_post.author, self.user)
        self.assertEqual(Post.objects.count(), 1)

    def test_delete_post(self):
        response = self.client.delete(self.detail_url)

        deleted_post = Post.objects.filter(pk=self.post.pk).first()

        self.assertEqual(response.status_code, status.HTTP_204_NO_CONTENT)
        self.assertIsNone(deleted_post)


def make_image():
    buffer = io.BytesIO()
    Image.new('RGB', (10, 10)).save(buffer, format='PNG')
    return SimpleUploadedFile('frame.png', buffer.getvalue(), content_type='image/png')


MEDIA_ROOT = tempfile.mkdtemp()


@override_settings(MEDIA_ROOT=MEDIA_ROOT)
class UnattendedItemAPITests(APITestCase):
    @classmethod
    def tearDownClass(cls):
        shutil.rmtree(MEDIA_ROOT, ignore_errors=True)
        super().tearDownClass()

    def setUp(self):
        self.user = get_user_model().objects.create_user(username='edge', password='edge-password')
        self.token = Token.objects.create(user=self.user)
        self.client.credentials(HTTP_AUTHORIZATION=f'Token {self.token.key}')
        self.list_url = reverse('unattendeditem-list')

    def create_item(self, **overrides):
        payload = {
            'image': make_image(),
            'item_label': 'cell phone',
            'location': '5589 열람실',
            'first_seen_at': '2026-12-07T10:00:00+09:00',
            'unattended_seconds': 95,
        }
        payload.update(overrides)
        return self.client.post(self.list_url, payload, format='multipart')

    def status_url(self, item_id):
        return reverse('unattendeditem-update-status', args=[item_id])

    def test_create_makes_item_and_published_post(self):
        response = self.create_item()

        item = UnattendedItem.objects.get()
        self.assertEqual(response.status_code, status.HTTP_201_CREATED)
        self.assertEqual(item.status, UnattendedItem.Status.PENDING)
        self.assertEqual(item.post.author, self.user)
        self.assertEqual(item.post.title, '[5589 열람실] cell phone 방치')
        self.assertIn('방치 시간: 1분 35초', item.post.text)
        self.assertIsNotNone(item.post.published_date)
        self.assertTrue(response.data['image_url'].endswith('.png'))
        self.assertNotIn('image', response.data)

    def test_create_without_token_is_rejected(self):
        self.client.credentials()
        response = self.create_item()

        self.assertEqual(response.status_code, status.HTTP_401_UNAUTHORIZED)
        self.assertEqual(Post.objects.count(), 0)

    def test_create_without_image_creates_nothing(self):
        response = self.client.post(self.list_url, {
            'item_label': 'cell phone',
            'location': '5589 열람실',
            'first_seen_at': '2026-12-07T10:00:00+09:00',
            'unattended_seconds': 95,
        }, format='multipart')

        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)
        self.assertEqual(Post.objects.count(), 0)
        self.assertEqual(UnattendedItem.objects.count(), 0)

    def test_list_is_newest_first_and_readable_without_token(self):
        first = self.create_item().data['id']
        second = self.create_item(item_label='backpack').data['id']
        self.client.credentials()

        response = self.client.get(self.list_url)

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual([item['id'] for item in response.data['results']], [second, first])

    def test_list_filters_by_status(self):
        pending = self.create_item().data['id']
        recovered = self.create_item().data['id']
        self.client.patch(self.status_url(recovered), {'status': 'RECOVERED'}, format='json')

        response = self.client.get(self.list_url, {'status': 'PENDING'})

        self.assertEqual([item['id'] for item in response.data['results']], [pending])

    def test_list_rejects_unknown_status_filter(self):
        response = self.client.get(self.list_url, {'status': 'DONE'})

        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)

    def test_since_id_returns_only_newer_items_oldest_first(self):
        first = self.create_item().data['id']
        second = self.create_item().data['id']
        third = self.create_item().data['id']

        response = self.client.get(self.list_url, {'since_id': first})

        self.assertEqual([item['id'] for item in response.data['results']], [second, third])

    def test_since_id_with_no_newer_items_is_empty(self):
        last = self.create_item().data['id']

        response = self.client.get(self.list_url, {'since_id': last})

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data['results'], [])

    def test_since_id_must_be_non_negative_integer(self):
        response = self.client.get(self.list_url, {'since_id': 'abc'})

        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)

    def test_retrieve_item(self):
        item_id = self.create_item().data['id']

        response = self.client.get(reverse('unattendeditem-detail', args=[item_id]))

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data['location'], '5589 열람실')

    def test_update_status_records_time(self):
        item_id = self.create_item().data['id']

        response = self.client.patch(self.status_url(item_id), {'status': 'RECOVERED'}, format='json')

        item = UnattendedItem.objects.get(pk=item_id)
        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(response.data['status'], 'RECOVERED')
        self.assertEqual(item.status, UnattendedItem.Status.RECOVERED)
        self.assertIsNotNone(item.status_updated_at)

    def test_update_status_can_go_back_to_pending(self):
        item_id = self.create_item().data['id']
        self.client.patch(self.status_url(item_id), {'status': 'RECOVERED'}, format='json')

        response = self.client.patch(self.status_url(item_id), {'status': 'PENDING'}, format='json')

        self.assertEqual(response.status_code, status.HTTP_200_OK)
        self.assertEqual(UnattendedItem.objects.get(pk=item_id).status, UnattendedItem.Status.PENDING)

    def test_update_status_rejects_unknown_value(self):
        item_id = self.create_item().data['id']

        response = self.client.patch(self.status_url(item_id), {'status': 'DONE'}, format='json')

        self.assertEqual(response.status_code, status.HTTP_400_BAD_REQUEST)
        self.assertEqual(UnattendedItem.objects.get(pk=item_id).status, UnattendedItem.Status.PENDING)

    def test_update_status_without_token_is_rejected(self):
        item_id = self.create_item().data['id']
        self.client.credentials()

        response = self.client.patch(self.status_url(item_id), {'status': 'RECOVERED'}, format='json')

        self.assertEqual(response.status_code, status.HTTP_401_UNAUTHORIZED)
        self.assertEqual(UnattendedItem.objects.get(pk=item_id).status, UnattendedItem.Status.PENDING)

    def test_item_cannot_be_edited_or_deleted_directly(self):
        item_id = self.create_item().data['id']
        detail_url = reverse('unattendeditem-detail', args=[item_id])

        self.assertEqual(self.client.patch(detail_url, {'location': 'x'}, format='json').status_code,
                         status.HTTP_405_METHOD_NOT_ALLOWED)
        self.assertEqual(self.client.delete(detail_url).status_code, status.HTTP_405_METHOD_NOT_ALLOWED)

    def test_blog_shows_status_badge_only_on_event_posts(self):
        self.create_item()
        Post.objects.create(author=self.user, title='일반 글', text='본문', published_date=timezone.now())

        response = self.client.get(reverse('post_list'))

        self.assertContains(response, '미확인', count=1)
