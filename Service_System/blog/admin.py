from django.contrib import admin
from .models import Post, UnattendedItem

admin.site.register(Post)


@admin.register(UnattendedItem)
class UnattendedItemAdmin(admin.ModelAdmin):
    list_display = ('id', 'location', 'item_label', 'unattended_seconds', 'status', 'status_updated_at')
    list_filter = ('status', 'item_label')
