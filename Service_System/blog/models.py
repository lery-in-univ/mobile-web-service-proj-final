from django.db import models
from django.utils import timezone

class Post(models.Model):
    author = models.ForeignKey('auth.User', on_delete=models.CASCADE)
    title = models.CharField(max_length=200)
    text = models.TextField()
    created_date = models.DateTimeField(default=timezone.now)
    published_date = models.DateTimeField(blank=True, null=True)
    image = models.ImageField(upload_to='images/%Y/%m/%d/', default='images/default_error.png')
    liked_by = models.ManyToManyField('auth.User', blank=True, related_name='liked_posts')

    def publish(self):
        self.published_date = timezone.now()
        self.save()

    def __str__(self):
        return self.title

class InterestSettings(models.Model):
    label = models.CharField(max_length=100, unique=True)

class UnattendedItem(models.Model):
    class Status(models.TextChoices):
        PENDING = 'PENDING', '미확인'
        CONFIRMED = 'CONFIRMED', '확인'
        RECOVERED = 'RECOVERED', '회수 완료'
        FALSE_POSITIVE = 'FALSE_POSITIVE', '오탐'

    post = models.OneToOneField(Post, on_delete=models.CASCADE, related_name='unattended_item')
    item_label = models.CharField(max_length=100)
    location = models.CharField(max_length=100)
    first_seen_at = models.DateTimeField()
    unattended_seconds = models.PositiveIntegerField()
    status = models.CharField(max_length=20, choices=Status.choices, default=Status.PENDING)
    status_updated_at = models.DateTimeField(blank=True, null=True)

    def __str__(self):
        return f'{self.location} {self.item_label} ({self.get_status_display()})'
