import os
import pathlib
import time
from datetime import datetime, timedelta

import cv2
import requests

from unattended import UnattendedJudge


class ChangeDetection:
  INTEREST_REFRESH_SEC = 10

  def __init__(self, unattended_sec, item_grace_sec, send_retry_sec):
    self.HOST = os.environ['BLOG_HOST']
    self.location = os.environ['EDGE_LOCATION']
    self.judge = UnattendedJudge(unattended_sec, item_grace_sec, send_retry_sec)
    self.clock_origin = None

    res = requests.post(self.HOST + '/api-token-auth/', {
      'username': os.environ['BLOG_USERNAME'],
      'password': os.environ['BLOG_PASSWORD']
    }, timeout=10)
    res.raise_for_status()
    self.token = res.json()['token']

    self.interest_labels = set()
    self.refresh_interests()

  def refresh_interests(self):
    self.last_interest_fetch = time.monotonic()

    headers = {'Authorization': 'Token ' + self.token}
    try:
      res = requests.get(self.HOST + '/api_root/InterestSettings/', headers=headers, timeout=10)
      res.raise_for_status()
    except requests.RequestException as e:
      print(f'감시 대상 조회 실패, 이전 목록 유지: {e}')
      return

    self.interest_labels = set(res.json()['labels'])
    print(self.interest_labels)

  def add(self, detections, now, save_dir, frame):
    if time.monotonic() - self.last_interest_fetch > self.INTEREST_REFRESH_SEC:
      self.refresh_interests()

    if self.clock_origin is None:
      self.clock_origin = (now, datetime.now().astimezone())

    labels = {label for label, _ in detections}
    for item in self.judge.update(labels, self.interest_labels, now):
      boxes = [xyxy for label, xyxy in detections if label == item.label]
      if not boxes:
        continue

      item.last_send_try = now
      item.reported = self.send(item, now, boxes, save_dir, frame)

  def to_datetime(self, moment):
    origin_now, origin_datetime = self.clock_origin
    return origin_datetime + timedelta(seconds=moment - origin_now)

  def send(self, item, now, boxes, save_dir, frame):
    image = frame.copy()
    for x1, y1, x2, y2 in boxes:
      cv2.rectangle(image, (int(x1), int(y1)), (int(x2), int(y2)), (0, 0, 255), 3)

    save_path = pathlib.Path(save_dir) / 'unattended'
    save_path.mkdir(parents=True, exist_ok=True)
    full_path = save_path / '{0:%Y%m%d-%H%M%S}-{1}.jpg'.format(datetime.now(), item.label.replace(' ', '_'))
    cv2.imwrite(str(full_path), image)

    headers = {'Authorization': 'Token ' + self.token, 'Accept': 'application/json'}
    data = {
      'item_label': item.label,
      'location': self.location,
      'first_seen_at': self.to_datetime(item.first_seen).isoformat(),
      'unattended_seconds': int(self.judge.unattended_seconds(item, now)),
    }

    try:
      with open(full_path, 'rb') as image_file:
        res = requests.post(self.HOST + '/api_root/UnattendedItem/', data=data,
                            files={'image': image_file}, headers=headers, timeout=10)
    except requests.RequestException as e:
      print(f'방치 이벤트 게시 실패, 다시 시도 예정: {e}')
      return False

    print(res.status_code, res.text)
    return res.ok
