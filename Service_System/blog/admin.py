from django.contrib import admin
from .models import Post, UnattendedItem

admin.site.register(Post)


@admin.register(UnattendedItem)
class UnattendedItemAdmin(admin.ModelAdmin):
    list_display = ('id', 'location', 'item_label', 'unattended_seconds')
    list_filter = ('item_label',)
