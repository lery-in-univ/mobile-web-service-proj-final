from django.db import transaction
from django.utils import timezone
from blog.models import Post, UnattendedItem
from rest_framework import serializers

class PostSerializer(serializers.ModelSerializer):
    liked = serializers.SerializerMethodField()

    def get_liked(self, obj):
        request = self.context['request']
        if request.user.is_authenticated:
            return obj.liked_by.filter(pk=request.user.pk).exists()
        return False

    class Meta:
        model = Post
        fields = ('id', 'liked', 'author', 'title', 'text', 'created_date', 'published_date', 'image')


class UnattendedItemSerializer(serializers.ModelSerializer):
    image = serializers.ImageField(write_only=True)
    image_url = serializers.ImageField(source='post.image', read_only=True)

    class Meta:
        model = UnattendedItem
        fields = (
            'id', 'post', 'item_label', 'location', 'first_seen_at', 'unattended_seconds',
            'status', 'status_updated_at', 'image', 'image_url',
        )
        read_only_fields = ('post', 'status', 'status_updated_at')

    def create(self, validated_data):
        author = validated_data.pop('author')
        image = validated_data.pop('image')
        minutes, seconds = divmod(validated_data['unattended_seconds'], 60)
        first_seen_at = timezone.localtime(validated_data['first_seen_at'])

        with transaction.atomic():
            post = Post.objects.create(
                author=author,
                title=f"[{validated_data['location']}] {validated_data['item_label']} 방치",
                text=(
                    f"장소: {validated_data['location']}\n"
                    f"물품: {validated_data['item_label']}\n"
                    f"처음 나타난 시각: {first_seen_at:%Y-%m-%d %H:%M:%S}\n"
                    f"방치 시간: {minutes}분 {seconds}초"
                ),
                image=image,
                published_date=timezone.now(),
            )
            return UnattendedItem.objects.create(post=post, **validated_data)


class UnattendedItemStatusSerializer(serializers.Serializer):
    status = serializers.ChoiceField(choices=UnattendedItem.Status.choices)
