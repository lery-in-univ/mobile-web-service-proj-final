from django.shortcuts import render, get_object_or_404, redirect
from django.utils import timezone
from .models import Post, InterestSettings, UnattendedItem
from .forms import PostForm
from rest_framework import mixins, viewsets
from rest_framework.decorators import action
from rest_framework.exceptions import ValidationError
from rest_framework.response import Response
from rest_framework.authentication import TokenAuthentication
from rest_framework.permissions import IsAuthenticatedOrReadOnly, IsAuthenticated
from .serializers import PostSerializer, UnattendedItemSerializer, UnattendedItemStatusSerializer

def post_list(request):
    posts = Post.objects.filter(
        published_date__lte=timezone.now()
    ).select_related('unattended_item').order_by('published_date')
    return render(request, 'blog/post_list.html', {'posts': posts})

def post_detail(request, pk):
    post = get_object_or_404(Post, pk=pk)
    return render(request, 'blog/post_detail.html', {'post': post})

def post_new(request):
    if request.method == "POST":
        form = PostForm(request.POST)
        if form.is_valid():
            post = form.save(commit=False)
            post.author = request.user
            post.published_date = timezone.now()
            post.save()
            return redirect('post_detail', pk=post.pk)
    else:
        form = PostForm()
    return render(request, 'blog/post_edit.html', {'form': form})

def post_edit(request, pk):
    post = get_object_or_404(Post, pk=pk)
    if request.method == "POST":
        form = PostForm(request.POST, instance=post)
        if form.is_valid():
            post = form.save(commit=False)
            post.author = request.user
            post.published_date = timezone.now()
            post.save()
            return redirect('post_detail', pk=post.pk)
    else:
        form = PostForm(instance=post)
    return render(request, 'blog/post_edit.html', {'form': form})

def js_test(request):
    return render(request, 'blog/js_test.html', {})

class IntruderImage(viewsets.ModelViewSet):
    queryset = Post.objects.all()
    serializer_class = PostSerializer
    authentication_classes = (TokenAuthentication,)
    permission_classes = (IsAuthenticatedOrReadOnly,)

    # JSON 응답 받는 형태로 접근하기 위함
    @action(detail=True, methods=['post'], permission_classes=[IsAuthenticated])
    def like(self, request, pk=None):
        post = self.get_object()
        post.liked_by.add(request.user)
        return Response({'liked': True})

    @action(detail=True, methods=['post'], url_path='like/cancel', permission_classes=[IsAuthenticated])
    def like_cancel(self, request, pk=None):
        post = self.get_object()
        post.liked_by.remove(request.user)
        return Response({'liked': False})


class UnattendedItemViewSet(mixins.CreateModelMixin,
                            mixins.ListModelMixin,
                            mixins.RetrieveModelMixin,
                            viewsets.GenericViewSet):
    queryset = UnattendedItem.objects.select_related('post')
    serializer_class = UnattendedItemSerializer
    authentication_classes = (TokenAuthentication,)
    permission_classes = (IsAuthenticatedOrReadOnly,)

    def get_queryset(self):
        queryset = super().get_queryset()

        status = self.request.query_params.get('status')
        if status is not None:
            if status not in UnattendedItem.Status.values:
                raise ValidationError({'status': f'다음 중 하나여야 합니다: {", ".join(UnattendedItem.Status.values)}'})
            queryset = queryset.filter(status=status)

        return queryset.order_by('-id')

    def perform_create(self, serializer):
        serializer.save(author=self.request.user)

    @action(detail=True, methods=['patch'], url_path='status', permission_classes=[IsAuthenticated])
    def update_status(self, request, pk=None):
        item = self.get_object()
        serializer = UnattendedItemStatusSerializer(data=request.data)
        serializer.is_valid(raise_exception=True)

        item.status = serializer.validated_data['status']
        item.status_updated_at = timezone.now()
        item.save(update_fields=['status', 'status_updated_at'])

        return Response(self.get_serializer(item).data)


class InterestSettingsViewSet(viewsets.ViewSet):
    queryset = InterestSettings.objects.all()
    authentication_classes = (TokenAuthentication,)
    permission_classes = (IsAuthenticated,)

    def list(self, request):
        labels = list(InterestSettings.objects.values_list('label', flat=True))
        return Response({'labels': labels})

    @action(detail=False, methods=['put'], url_path='save')
    def save(self, request):
        labels = request.data.get('labels')

        # 전부 삭제하고 다시 만들기
        InterestSettings.objects.all().delete()
        InterestSettings.objects.bulk_create(
            [InterestSettings(label=label) for label in labels]
        )
    
        return Response({'labels': labels})
