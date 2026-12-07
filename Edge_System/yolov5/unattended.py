from dataclasses import dataclass


@dataclass
class WatchedItem:
  label: str
  first_seen: float
  last_seen: float
  reported: bool = False
  last_send_try: float = float('-inf')


class UnattendedJudge:
  def __init__(self, unattended_sec, item_grace_sec, send_retry_sec):
    self.unattended_sec = unattended_sec
    self.item_grace_sec = item_grace_sec
    self.send_retry_sec = send_retry_sec
    self.last_person_seen = float('-inf')
    self.items = {}

  def unattended_seconds(self, item, now):
    return now - max(item.first_seen, self.last_person_seen)

  def update(self, labels, targets, now):
    if 'person' in labels:
      self.last_person_seen = now

    for label in labels & targets:
      if label in self.items:
        self.items[label].last_seen = now
      else:
        self.items[label] = WatchedItem(label=label, first_seen=now, last_seen=now)

    self.items = {
      label: item for label, item in self.items.items()
      if label in targets and now - item.last_seen <= self.item_grace_sec
    }

    return [
      item for item in self.items.values()
      if not item.reported
      and self.unattended_seconds(item, now) >= self.unattended_sec
      and now - item.last_send_try >= self.send_retry_sec
    ]
