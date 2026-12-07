# 전체 아키텍처

## 구성도

```mermaid
flowchart LR
    cam["MacBook 내장 카메라"]

    subgraph edge["Edge System (MacBook, Python)"]
        detect["YOLOv5 검출 (1-1, 1-2)"]
        change["클래스 단위 Change Detection (1-3)"]
        judge["방치 판정 (F1)"]
        cd["게시 (1-4)"]
        detect --> change --> judge --> cd
    end

    subgraph service["Service System (Django, PythonAnywhere)"]
        auth["/api-token-auth/"]
        interest["/api_root/InterestSettings/"]
        item["/api_root/UnattendedItem/"]
        status["/api_root/UnattendedItem/{id}/status/"]
        post[("Post")]
        blog["웹 블로그"]
        item -- "함께 생성" --> post
        post --> blog
    end

    subgraph client["Client System (Android)"]
        login["로그인"]
        list["목록 / 상세"]
        poller["polling 알림 (F3)"]
        statusBtn["상태 변경 (F2)"]
    end

    browser["브라우저"]

    cam -- "영상" --> detect
    cd -- "POST 방치 이벤트 (HTTPS 443)" --> item
    interest -- "GET 감시 대상 (HTTPS 443)" --> cd
    login -- "POST 토큰 발급 (HTTPS 443)" --> auth
    item -- "GET 목록, 상세 (HTTPS 443)" --> list
    item -- "GET since_id (HTTPS 443)" --> poller
    statusBtn -- "POST 상태 변경 (HTTPS 443)" --> status
    blog -- "HTTPS 443" --> browser
```

- 로컬 개발 중에는 Django를 `127.0.0.1:8000`(에뮬레이터에서는 `10.0.2.2:8000`)에서 HTTP로 띄운다.
- 배포 후에는 PythonAnywhere 주소로 HTTPS(443)를 쓴다.
- Edge는 MacBook 한 대에서만 돌리고, 영상은 내장 카메라로 받는다. 같은 조건의 반복 비교가 필요할 때는 내장 카메라로 미리 찍어 둔 영상 파일을 입력으로 쓴다.

## 데이터 흐름

1. Edge가 시작할 때 계정 정보로 토큰을 받고, 감시 대상 물품 목록(`InterestSettings`)을 읽는다. 목록은 10초마다 다시 읽는다.
2. 매 프레임 YOLOv5 검출 결과에서 감시 대상 물품 클래스와 person이 있는지 본다.
3. 물품이 있는 동안 사람을 마지막으로 본 뒤의 시간을 재고, 임계값을 넘으면 그 물품에 대해 방치 이벤트를 한 번만 보낸다(F1).
4. 서버는 한 트랜잭션 안에서 방치 이벤트(`status=PENDING`)와 블로그 글(Post)을 함께 만든다.
5. 앱은 켜져 있는 동안 10초마다 `since_id`로 새 방치 이벤트를 조회하고, 있으면 알림을 띄운다(F3).
6. 관리자가 상세 화면에서 상태를 바꾸면 `POST .../status/`로 저장한다(F2). 웹 블로그의 해당 글에도 같은 상태가 보인다.

## 데이터 모델

블로그 글(Post)과 감지 사건(방치 이벤트)을 나눈다. Post는 블로그에 보이는 결과물이고, 처리 상태처럼 사건이 끝날 때까지 바뀌는 값은 방치 이벤트가 가진다. 앱에서 직접 올린 일반 글처럼 감지와 무관한 Post에는 감지 정보가 붙지 않는다.

### Post (기존, 변경 없음)

| 필드 | 타입 | 설명 |
|---|---|---|
| `author` | FK User | 작성 계정. 방치 이벤트로 만들어진 글은 Edge 계정 |
| `title` | Char | 방치 이벤트로 만들어진 글은 `[장소] 물품 방치` 형식 |
| `text` | Text | 사람이 읽는 요약 |
| `image` | Image | 방치 이벤트로 만들어진 글은 게시 시점 프레임에 물품 bbox를 그린 이미지 |
| `created_date`, `published_date` | DateTime | |

### UnattendedItem (방치 이벤트, 신규)

| 필드 | 타입 | 설명 |
|---|---|---|
| `post` | 1:1 Post | 이 이벤트로 만들어진 블로그 글. Post를 지우면 이벤트도 지워진다 |
| `item_label` | Char | COCO 클래스 이름 |
| `location` | Char | Edge 설치 장소 이름 |
| `first_seen_at` | DateTime | 물품이 처음 나타난 시각 |
| `unattended_seconds` | Integer | 게시 시점까지 사람 없이 남아 있던 시간 |
| `status` | Char, choices | `PENDING`(미확인), `CONFIRMED`(확인), `RECOVERED`(회수 완료), `FALSE_POSITIVE`(오탐). 기본값 `PENDING` |
| `status_updated_at` | DateTime, null | 마지막 상태 변경 시각 |

## API

| 메서드 | 경로 | 호출 주체 | 설명 | 비고 |
|---|---|---|---|---|
| POST | `/api-token-auth/` | Edge, Client | 계정으로 토큰 발급 | 기존 |
| GET | `/api_root/InterestSettings/` | Edge | 감시 대상 물품 목록 | 기존 |
| PUT | `/api_root/InterestSettings/save/` | Client | 감시 대상 물품 목록 저장 | 기존 |
| POST | `/api_root/UnattendedItem/` | Edge | 방치 이벤트 게시(multipart). 서버가 이벤트와 Post를 함께 만든다 | 1-4, 2-3 |
| GET | `/api_root/UnattendedItem/` | Client | 목록. 이미지 URL(`image_url`) 포함. `?status=`, `?since_id=` 지원, 최신순(`since_id`가 있으면 오래된 순). 잘못된 필터 값은 400 | 2-4, F3 |
| GET | `/api_root/UnattendedItem/{id}/` | Client | 상세 | 2-4 |
| POST | `/api_root/UnattendedItem/{id}/status/` | Client | 처리 상태 변경. body `{"status": "RECOVERED"}` | F2 |
| GET, POST | `/api_root/Post/` | Client 등 | 일반 블로그 글 조회와 작성 | 기존, 변경 없음 |

방치 이벤트 게시 요청에는 `image`, `item_label`, `location`, `first_seen_at`, `unattended_seconds`가 들어간다. Post의 제목과 본문은 이 값으로 서버가 만든다.

인증은 모두 `Authorization: Token <토큰>` 헤더를 쓴다. 조회는 비로그인도 허용하던 기존 정책을 유지하고, 게시와 상태 변경은 로그인한 사용자만 할 수 있다.

## 폴더 구조

```
/
├── Edge_System/
│   └── yolov5/            YOLOv5 원본 + 방치 판정·게시
├── Service_System/        Django 프로젝트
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

방치 판정 파라미터(임계값 등)는 비밀값이 아니므로 Edge 실행 인자로 받는다. 목록은 F1 문서에 있다.
