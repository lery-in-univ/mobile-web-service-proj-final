# 설계 문서

영상 기반 방치 물품 감지 및 알림 시스템의 설계 문서 모음이다. 카메라 영상에서 주인 없이 오래 남아 있는 물품을 찾아 서버에 기록하고, 관리자가 Android 앱에서 알림을 받아 처리 상태를 관리한다.

## 문서 목록

| 문서 | 내용 |
|---|---|
| [requirements.md](requirements.md) | 기본 요구조건(1-1 ~ 3-3)별 구현 방식과 구현 위치 |
| [architecture.md](architecture.md) | 시스템 구성도, 데이터 모델, API, 폴더 구조, 환경변수 |
| [design-principles.md](design-principles.md) | 설계 판단 기준 |
| [implementation-principles.md](implementation-principles.md) | 커밋, 비밀값, 코드 작성 규칙 |
| [f1-unattended-detection.md](f1-unattended-detection.md) | F1 방치 물품 판정 |
| [f2-status-management.md](f2-status-management.md) | F2 처리 상태 관리 |
| [f3-new-event-alert.md](f3-new-event-alert.md) | F3 새 이벤트 알림 |

## 자유 기능 요약

| 번호 | 기능 | 해결하는 문제 | 시스템 |
|---|---|---|---|
| F1 | 방치 물품 판정 | 물체가 나타날 때마다 게시물이 생겨 방치된 물건만 골라낼 수 없다 | Edge |
| F2 | 처리 상태 관리 | 게시물이 쌓이기만 하고 처리됐는지 알 수 없다 | Service, Client |
| F3 | 새 이벤트 알림 | 관리자가 앱을 열어 직접 새로고침해야 새 이벤트를 안다 | Service, Client |

## 미결 사항

- 감시 대상 클래스: cell phone, backpack, handbag, laptop, umbrella, book 6종으로 할지, cell phone 하나로 좁힐지
- 사람 부재 기준: 물품 근처에 사람이 없는 것(현재 초안)으로 할지, 화면 전체에 사람이 없는 것으로 할지
- 영상 입력: USB 웹캠으로 할지, RTSP 스트림으로 할지
- 저장소 history에 남은 비밀값 처리: 키와 토큰만 재발급할지, history까지 정리할지
