# F2 처리 상태 관리

| 항목 | 내용 |
|---|---|
| 관련 시스템 | Service, Client |
| 새로 작성할 파일 | `Service_System/blog/migrations/` 아래 상태 필드 migration |
| 수정할 파일 | `Service_System/blog/models.py`, `serializers.py`, `views.py`, `templates/blog/`, `Client_System/.../PostDetailActivity.java`, `MainActivity.java`, `ImageAdapter.java`, 레이아웃 XML |

## 문제 정의

기존 게시물에는 처리 여부를 기록할 곳이 없다. 방치 이벤트가 쌓이면 어느 것을 이미 확인했는지, 회수까지 끝났는지, 잘못 감지한 것인지 알 수 없다. 관리자가 여럿이면 같은 물건을 두 번 확인하러 가게 된다.

관찰: 기존 시스템에서는 게시물 목록을 봐도 처리된 건과 처리되지 않은 건을 구분할 방법이 없다. 적용 후에는 상태별 건수를 목록 필터로 바로 확인할 수 있다.

## 설계

### 상태

| 값 | 화면 표시 | 의미 |
|---|---|---|
| `PENDING` | 미확인 | Edge가 게시한 직후 |
| `CONFIRMED` | 확인 | 관리자가 이미지를 보고 실제 방치로 판단함 |
| `RECOVERED` | 회수 완료 | 물품을 회수함 |
| `FALSE_POSITIVE` | 오탐 | 방치가 아니었음(주인이 근처에 있었음, 잘못 검출 등) |

상태 사이의 이동 순서는 강제하지 않는다. 관리자가 잘못 눌렀을 때 되돌릴 수 있어야 하고, 확인 없이 바로 회수하는 경우도 있기 때문이다.

### Service

- `Post`에 `status`, `status_updated_at`, `handled_by`를 추가한다.
- `IntruderImage` ViewSet에 `@action(detail=True, methods=['patch'], url_path='status')`를 추가한다.
  - body: `{"status": "RECOVERED"}`
  - 로그인한 사용자만 호출할 수 있다.
  - 정의되지 않은 값이면 400을 돌려준다.
  - 저장할 때 `status_updated_at`과 `handled_by`를 서버가 채운다.
- 목록 API에 `?status=` 필터를 추가한다.
- 웹 블로그 목록과 상세에 상태 배지를 표시한다.

### Client

- 상세 화면에 "확인", "회수 완료", "오탐" 버튼을 둔다. 누르면 PATCH를 보내고, 성공하면 화면의 상태를 갱신한다.
- 상세 화면에 마지막 변경 시각과 처리자를 표시한다.
- 목록 항목에 상태 배지를 표시하고, 상단에서 상태별로 거를 수 있게 한다.

### 버린 대안

| 대안 | 버린 이유 |
|---|---|
| 상태 변경 이력 테이블 | 누가 언제 바꿨는지 전체 이력을 남길 수 있지만, 이번 시나리오에서는 마지막 상태와 처리자만 있으면 충분하다 |
| 처리한 게시물을 삭제 | 회수 기록과 오탐 기록이 사라져 나중에 오탐 비율 같은 값을 볼 수 없다 |
| 기존 PUT/PATCH(`/api_root/Post/{id}/`)로 상태만 수정 | 앱에서 다른 필드까지 바꿀 수 있게 열린다. 상태 전용 action으로 범위를 좁힌다 |
| 상태 순서 강제(미확인 → 확인 → 회수) | 잘못 누른 상태를 되돌릴 수 없다 |

## 구현 위치

구현 후 채운다.

| 시스템 | 위치 |
|---|---|
| Service | `models.py` `Post.status` 등 |
| Service | `views.py` `IntruderImage.update_status()` |
| Service | `views.py` `IntruderImage.get_queryset()` 상태 필터 |
| Client | `PostDetailActivity.java` 상태 버튼과 PATCH 요청 |
| Client | `ImageAdapter.java` 상태 배지 |

## 기존 코드와의 차이

- 기존 `Post` 모델과 ViewSet에 필드와 action을 더한다. 기존 좋아요 action과 같은 방식이다.
- 기존 상세 화면에 버튼 영역을 추가한다.

## 증빙 계획

| 구분 | 입력 | 기대 결과 |
|---|---|---|
| 적용 전 | 기존 목록 화면 | 처리 여부를 알 수 없음 |
| 적용 후 | 같은 게시물들에 상태 지정 | 목록에서 상태별로 구분, 웹과 앱에 같은 상태 표시 |
| 정상 사례 | 앱에서 "회수 완료" 누름 | 앱과 웹 블로그 모두 회수 완료로 표시, 처리자와 시각 기록 |
| 예외 사례 | 정의되지 않은 상태 값으로 PATCH | 400 응답, 상태 변경 없음 |
| 예외 사례 | 토큰 없이 PATCH | 401 응답, 상태 변경 없음 |

## 한계

- 두 관리자가 거의 동시에 상태를 바꾸면 나중 요청이 앞 요청을 덮어쓴다.
- 상태 변경 이력은 마지막 한 건만 남는다.
- 웹 블로그에서는 상태를 보여 주기만 하고 바꾸지는 않는다(admin 화면에서는 바꿀 수 있다).
