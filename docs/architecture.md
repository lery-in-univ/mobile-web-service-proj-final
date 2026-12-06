# 전체 아키텍처

## 구성도

```mermaid
flowchart LR
    cam["웹캠"]

    subgraph edge["Edge System (PC, Python)"]
        detect["detect.py<br/>YOLOv5 검출 (1-1, 1-2)"]
        tracker["tracker.py<br/>동일 객체 추적 (1-3)"]
        judge["unattended.py<br/>방치 판정 (F1)"]
        cd["changedetection.py<br/>게시 (1-4)"]
        detect --> tracker --> judge --> cd
    end

    subgraph service["Service System (Django, PythonAnywhere)"]
        auth["/api-token-auth/"]
        interest["/api_root/InterestSettings/"]
        post["/api_root/Post/"]
        status["/api_root/Post/{id}/status/"]
        blog["웹 블로그"]
    end

    subgraph client["Client System (Android)"]
        login["로그인"]
        list["목록 / 상세"]
        poller["polling 알림 (F3)"]
        statusBtn["상태 변경 (F2)"]
    end

    browser["브라우저"]

    cam -- "USB" --> detect
    cd -- "POST 게시 (HTTPS 443)" --> post
    interest -- "GET 감시 대상 (HTTPS 443)" --> cd
    login -- "POST 토큰 발급 (HTTPS 443)" --> auth
    post -- "GET 목록, 상세, since_id (HTTPS 443)" --> list
    post -- "GET since_id (HTTPS 443)" --> poller
    statusBtn -- "PATCH 상태 (HTTPS 443)" --> status
    blog -- "HTTPS 443" --> browser
```

- 로컬 개발 중에는 Django를 `127.0.0.1:8000`(에뮬레이터에서는 `10.0.2.2:8000`)에서 HTTP로 띄운다.
- 배포 후에는 PythonAnywhere 주소로 HTTPS(443)를 쓴다.
- 영상 입력 방식(USB 웹캠 또는 RTSP)은 아직 정하지 않았다. 바뀌면 이 그림도 고친다.

## 데이터 흐름

1. Edge가 시작할 때 계정 정보로 토큰을 받고, 감시 대상 물품 목록(`InterestSettings`)을 읽는다. 목록은 10초마다 다시 읽는다.
2. 매 프레임 YOLOv5가 검출한 결과 중 감시 대상 물품은 `tracker.py`가 동일 객체로 묶어 track을 유지한다.
3. track마다 주변에 사람이 없던 시간을 재고, 임계값을 넘으면 그 track에 대해 한 번만 게시한다(F1).
4. 서버는 게시물을 `status=PENDING`으로 저장한다.
5. 앱은 켜져 있는 동안 10초마다 `since_id`로 새 게시물을 조회하고, 있으면 알림을 띄운다(F3).
6. 관리자가 상세 화면에서 상태를 바꾸면 `PATCH .../status/`로 저장한다(F2). 웹 블로그에도 반영된다.

## 데이터 모델

기존 `Post` 모델에 필드를 추가한다.

| 필드 | 타입 | 설명 | 기존/신규 |
|---|---|---|---|
| `author` | FK User | 게시한 계정(Edge 계정) | 기존 |
| `title` | Char | 예: `[5589] cell phone 방치 - 열람실 A` | 기존 |
| `text` | Text | 사람이 읽는 요약 | 기존 |
| `image` | Image | 대표 이미지. 프레임 전체에 해당 물품 bbox를 그린 것 | 기존 |
| `created_date`, `published_date` | DateTime | | 기존 |
| `item_label` | Char | COCO 클래스 이름 | 신규 |
| `location` | Char | Edge 설치 장소 이름 | 신규 |
| `first_seen_at` | DateTime, null | 물품이 처음 검출된 시각 | 신규 |
| `unattended_seconds` | Integer, null | 게시 시점까지 사람 없이 남아 있던 시간 | 신규 |
| `status` | Char, choices | `PENDING`(미확인), `CONFIRMED`(확인), `RECOVERED`(회수 완료), `FALSE_POSITIVE`(오탐). 기본값 `PENDING` | 신규 |
| `status_updated_at` | DateTime, null | 마지막 상태 변경 시각 | 신규 |
| `handled_by` | FK User, null | 마지막으로 상태를 바꾼 관리자 | 신규 |

신규 필드는 모두 기본값이나 null을 허용해서, 기존 게시물과 기존 API 호출이 깨지지 않게 한다.

## API

| 메서드 | 경로 | 호출 주체 | 설명 | 비고 |
|---|---|---|---|---|
| POST | `/api-token-auth/` | Edge, Client | 계정으로 토큰 발급 | 기존 |
| GET | `/api_root/InterestSettings/` | Edge | 감시 대상 물품 목록 | 기존 |
| PUT | `/api_root/InterestSettings/save/` | Client | 감시 대상 물품 목록 저장 | 기존 |
| POST | `/api_root/Post/` | Edge | 방치 이벤트 게시(multipart) | 기존 + 신규 필드 |
| GET | `/api_root/Post/` | Client | 목록. `?status=`, `?since_id=` 지원, 최신순 | 2-4, F3 |
| GET | `/api_root/Post/{id}/` | Client | 상세 | 2-4 |
| PATCH | `/api_root/Post/{id}/status/` | Client | 처리 상태 변경. body `{"status": "RECOVERED"}` | F2 |

인증은 모두 `Authorization: Token <토큰>` 헤더를 쓴다. 조회는 비로그인도 허용하던 기존 정책(`IsAuthenticatedOrReadOnly`)을 유지하고, 상태 변경은 로그인한 사용자만 할 수 있다.

## 폴더 구조

```
/
├── Edge_System/
│   └── yolov5/            YOLOv5 원본 + detect.py 연동, changedetection.py, tracker.py
├── Service_System/        Django 프로젝트(manage.py, mysite/, blog/)
├── Client_System/         Android 프로젝트
├── docs/                  설계 문서
├── README.md              실행 명령과 환경변수 이름
└── url.txt                서비스 URL, 저장소 주소, 조회용 계정
```

## 환경변수와 설정

값은 저장소에 올리지 않는다. 이름만 README에 적는다.

| 시스템 | 이름 | 용도 |
|---|---|---|
| Edge | `BLOG_HOST` | 서버 주소 |
| Edge | `BLOG_USERNAME`, `BLOG_PASSWORD` | 게시용 계정 |
| Edge | `EDGE_LOCATION` | 설치 장소 이름. 게시물 제목에 들어간다 |
| Service | `DJANGO_SECRET_KEY` | Django secret key |
| Service | `DJANGO_DEBUG` | 디버그 모드 여부 |
| Service | `DJANGO_ALLOWED_HOSTS` | 쉼표로 구분한 호스트 목록 |
| Client | `local.properties`의 `SERVER_URL` | 서버 주소. BuildConfig로 주입한다 |

방치 판정 파라미터(임계값 등)는 비밀값이 아니므로 `detect.py`의 CLI 인자로 받는다. 목록은 F1 문서에 있다.
