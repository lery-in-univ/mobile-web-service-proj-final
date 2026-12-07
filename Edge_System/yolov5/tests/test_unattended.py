import unittest

from unattended import UnattendedJudge

TARGETS = {'cell phone', 'backpack'}


def make_judge():
  return UnattendedJudge(unattended_sec=30, item_grace_sec=3, send_retry_sec=10)


def labels_of(items):
  return [item.label for item in items]


class UnattendedJudgeTests(unittest.TestCase):
  def test_reports_item_after_person_leaves_for_threshold(self):
    judge = make_judge()
    judge.update({'person', 'cell phone'}, TARGETS, now=0)

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=29), [])
    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=30)), ['cell phone'])

  def test_person_returning_resets_the_clock(self):
    judge = make_judge()
    judge.update({'person', 'cell phone'}, TARGETS, now=0)
    judge.update({'person', 'cell phone'}, TARGETS, now=20)

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=40), [])
    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=50)), ['cell phone'])

  def test_person_staying_never_reports(self):
    judge = make_judge()
    for now in range(0, 120, 5):
      self.assertEqual(judge.update({'person', 'cell phone'}, TARGETS, now=now), [])

  def test_item_placed_while_nobody_is_there_counts_from_first_seen(self):
    judge = make_judge()
    judge.update({'person'}, TARGETS, now=0)
    judge.update({'cell phone'}, TARGETS, now=100)

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=129), [])
    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=130)), ['cell phone'])

  def test_non_target_item_is_ignored(self):
    judge = make_judge()
    judge.update({'person', 'cup'}, TARGETS, now=0)

    self.assertEqual(judge.update({'cup'}, TARGETS, now=100), [])

  def test_short_detection_gap_keeps_the_item(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)
    judge.update(set(), TARGETS, now=2)

    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=30)), ['cell phone'])

  def test_long_detection_gap_restarts_the_item(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)
    judge.update(set(), TARGETS, now=10)

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=30), [])
    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=59), [])
    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=60)), ['cell phone'])

  def test_reported_item_is_not_reported_again(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)
    [item] = judge.update({'cell phone'}, TARGETS, now=30)
    item.reported = True

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=300), [])

  def test_failed_report_is_retried_after_interval(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)
    [item] = judge.update({'cell phone'}, TARGETS, now=30)
    item.last_send_try = 30

    self.assertEqual(judge.update({'cell phone'}, TARGETS, now=39), [])
    self.assertEqual(labels_of(judge.update({'cell phone'}, TARGETS, now=40)), ['cell phone'])

  def test_item_removed_from_targets_is_dropped(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)

    self.assertEqual(judge.update({'cell phone'}, {'backpack'}, now=30), [])
    self.assertEqual(judge.items, {})

  def test_each_item_class_is_judged_separately(self):
    judge = make_judge()
    judge.update({'cell phone'}, TARGETS, now=0)
    judge.update({'cell phone', 'backpack'}, TARGETS, now=20)

    self.assertEqual(labels_of(judge.update({'cell phone', 'backpack'}, TARGETS, now=30)), ['cell phone'])
    self.assertEqual(labels_of(judge.update({'cell phone', 'backpack'}, TARGETS, now=50)), ['cell phone', 'backpack'])


if __name__ == '__main__':
  unittest.main()
