# 기본 요구조건 대응

요구조건별로 무엇을 어디에 구현하는지 정리한다. 구현 위치는 폴더 이름을 바꾼 뒤의 저장소 기준 경로다. 구현이 끝나면 실제 함수명과 줄 번호로 고친다.

## 1. Edge System (Python)

| 번호 | 요구조건 | 구현 방식 | 구현 위치 |
|---|---|---|---|
| 1-1 | YOLOv5 pretrained model 사용 | `yolov5s.pt`를 그대로 쓴다 | `Edge_System/yolov5/detect.py`, `run()` |
| 1-2 | MS COCO 80 클래스 검출 | 검출은 80 클래스 전부 하고, 판정에서는 person과 감시 대상 물품만 쓴다 | `Edge_System/yolov5/detect.py`, `run()` |
| 1-3 | 같은 종류의 객체를 동일 객체로 구분하는 Change Detection | 같은 클래스끼리 프레임 간 bbox IoU로 매칭해 track을 유지한다 | `Edge_System/yolov5/tracker.py`, `ObjectTracker.update()` |
| 1-4 | 게시용 REST API 사용 | 방치 판정이 나면 이미지와 감지 정보를 multipart로 POST한다 | `Edge_System/yolov5/changedetection.py`, `send()` |
| 1-5 | 자유 기능 | F1 | |

## 2. Service System (Django, PythonAnywhere)

| 번호 | 요구조건 | 구현 방식 | 구현 위치 |
|---|---|---|---|
| 2-1 | 보안키를 이용한 로그인 | DRF Token 인증. Edge와 앱 모두 `/api-token-auth/`로 토큰을 받는다 | `Service_System/mysite/urls.py`, `Service_System/blog/views.py` |
| 2-2 | Image Blog 및 관리 | 기존 블로그 화면에 물품 종류, 장소, 방치 시간, 처리 상태를 표시한다. admin에도 등록한다 | `Service_System/blog/templates/blog/`, `Service_System/blog/admin.py` |
| 2-3 | 게시용 REST API 제공 | `POST /api_root/Post/` | `Service_System/blog/views.py`, `IntruderImage` |
| 2-4 | 이미지 목록·획득 REST API 제공 | `GET /api_root/Post/`(상태 필터, 최신순), `GET /api_root/Post/{id}/` | `Service_System/blog/views.py`, `IntruderImage` |
| 2-5 | 자유 기능 | F2, F3 | |

## 3. Client System (Android, Java)

| 번호 | 요구조건 | 구현 방식 | 구현 위치 |
|---|---|---|---|
| 3-1 | Image list view | 썸네일, 물품 종류, 장소, 방치 시간, 처리 상태를 RecyclerView로 보여 준다 | `Client_System/app/src/main/java/com/lery/common01/MainActivity.java`, `ImageAdapter.java` |
| 3-2 | 이미지 목록·획득 REST API 사용 | 목록과 상세 API를 호출하고 이미지를 내려받는다 | `MainActivity.java`, `PostDetailActivity.java` |
| 3-3 | 사용자 시나리오와 UI | 로그인 → 목록 → 알림 → 상세 → 처리 상태 변경 | `LoginActivity.java`(신규), `MainActivity.java`, `PostDetailActivity.java` |
| 3-4 | 자유 기능 | F2, F3 | |

## 사용자 시나리오

1. 시설 이용자가 책상 위에 휴대폰을 둔 채 자리를 떠난다.
2. Edge가 휴대폰을 추적하고, 주변에 사람이 없는 시간을 잰다.
3. 그 시간이 임계값(운영 30분, 데모 30초)을 넘으면 Edge가 휴대폰 사진과 장소, 방치 시간을 서버에 게시한다.
4. 관리자 앱이 polling으로 새 게시물을 발견하고 알림을 띄운다.
5. 관리자가 알림을 눌러 상세 화면에서 사진과 장소를 확인하고 "확인"으로 바꾼다.
6. 현장에서 휴대폰을 회수한 뒤 "회수 완료"로 바꾼다. 웹 블로그에도 같은 상태가 보인다.
