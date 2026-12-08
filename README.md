# 영상 기반 방치 물품 감지 및 알림 시스템

카메라 영상에서 사람과 물품을 검출하고, 사람이 사라진 뒤에도 일정 시간 남아 있는 물품을 서버에 게시합니다. 관리자는 Android 앱에서 알림을 받고 처리 상태를 관리합니다.

| 폴더 | 역할 | 기술 |
|---|---|---|
| `Edge_System/` | 카메라 영상 검출, 방치 판정, 서버 게시 | Python, YOLOv5 |
| `Service_System/` | 방치 이벤트 저장, 이미지 블로그, REST API | Python, Django, Django REST framework |
| `Client_System/` | 이벤트 목록·상세, 처리 상태 변경, 새 이벤트 알림 | Android(Java) |

설계 문서는 `docs/`에 있습니다. 배포 주소와 조회용 계정은 `url.txt`에 있습니다.

## Service_System

Python 3.12 이상이 필요합니다(Django 6.1).

```bash
cd Service_System
python3 -m venv venv
source venv/bin/activate
pip install -r requirements.txt

export DJANGO_SECRET_KEY=...
export DJANGO_DEBUG=true
export DJANGO_ALLOWED_HOSTS=127.0.0.1,10.0.2.2

python manage.py migrate
python manage.py createsuperuser
python manage.py runserver 0.0.0.0:8000
```

| 환경변수 | 설명 |
|---|---|
| `DJANGO_SECRET_KEY` | Django secret key. 필수 |
| `DJANGO_DEBUG` | `true`일 때만 DEBUG가 켜집니다. 로컬에서 업로드 이미지(`/media/`)를 보려면 켜야 합니다 |
| `DJANGO_ALLOWED_HOSTS` | 접속을 허용할 host 목록(쉼표로 구분). Android 에뮬레이터에서 접속하려면 `10.0.2.2`를 넣습니다 |

테스트:

```bash
python manage.py test blog
```

### PythonAnywhere 배포

1. 저장소를 clone하고 `Service_System`에서 venv 생성, `pip install -r requirements.txt`, `migrate`, `createsuperuser`, `collectstatic`을 실행합니다.
2. Web 탭에서 Manual configuration으로 앱을 만들고, Python 버전과 Virtualenv 경로를 venv에 맞춥니다.
3. WSGI 파일에서 `sys.path`에 `Service_System` 경로를 넣고, `DJANGO_SETTINGS_MODULE=mysite.settings`, `DJANGO_SECRET_KEY`, `DJANGO_ALLOWED_HOSTS=<아이디>.pythonanywhere.com`을 `os.environ`에 설정한 뒤 `get_wsgi_application()`을 호출합니다.
4. Static files에 `/static/` → `Service_System/staticfiles`, `/media/` → `Service_System/media`를 매핑하고 Reload합니다.

## Edge_System

opencv-python과 torch의 미리 빌드된 패키지가 있는 Python 버전으로 venv를 만듭니다. Python 3.15에서는 opencv-python 설치가 실패합니다.

```bash
cd Edge_System/yolov5
python3 -m venv venv
source venv/bin/activate
pip install -r requirements.txt

export BLOG_HOST=http://127.0.0.1:8000
export BLOG_USERNAME=...
export BLOG_PASSWORD=...
export EDGE_LOCATION=...

python detect.py --weights yolov5s.pt --source 0 --unattended-sec 30
```

| 환경변수 | 설명 |
|---|---|
| `BLOG_HOST` | Service 주소(끝에 `/` 없이) |
| `BLOG_USERNAME` | Service 계정 이름 |
| `BLOG_PASSWORD` | Service 계정 비밀번호 |
| `EDGE_LOCATION` | 카메라 설치 장소 이름. 게시물 제목에 들어갑니다 |

| 실행 인자 | 기본값 | 설명 |
|---|---|---|
| `--unattended-sec` | 1800 | 사람이 사라진 뒤 물품을 방치로 판정할 때까지의 시간(초) |
| `--item-grace-sec` | 3 | 물품이 이 시간 안에 다시 검출되면 계속 있는 것으로 봄(초) |
| `--send-retry-sec` | 10 | 게시 실패 후 다시 시도할 때까지의 간격(초) |

감시 대상 물품은 서버의 InterestSettings(앱의 관심 항목 설정 화면)에서 정합니다.

테스트:

```bash
python -m unittest tests.test_unattended
```

## Client_System

Android Studio로 `Client_System`을 열고 실행합니다(minSdk 29).

서버 주소는 `Client_System/local.properties`의 `SERVER_URL`로 정합니다. 값이 없으면 에뮬레이터에서 로컬 서버를 가리키는 `http://10.0.2.2:8000`을 씁니다.

```properties
SERVER_URL=https://<아이디>.pythonanywhere.com
```

앱을 실행하면 로그인 화면이 나오고, Service 계정으로 로그인합니다.
