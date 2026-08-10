# 세탁기 예약 시스템

자바 Swing 기반의 세탁기 예약 프로그램입니다.

## 주요 기능
- 세탁기별 예약 목록 확인
- 시간 중복 방지
- 예약 취소 및 전체 초기화
- 직관적인 UI 개선
- MySQL 연결 시도 실패 시에도 앱이 동작하도록 fallback 처리

## 실행 방법
1. JDK 17 이상 설치
2. 프로젝트 루트에서 다음 명령 실행

```bash
javac -d out $(find src -name "*.java")
java -cp out Main
```

## 데이터베이스 설정
기본 값은 MySQL 주소 `jdbc:mysql://127.0.0.1:3306/washerdb` 입니다.

```sql
CREATE DATABASE IF NOT EXISTS washerdb;
USE washerdb;

CREATE TABLE IF NOT EXISTS reservations (
    id INT AUTO_INCREMENT PRIMARY KEY,
    machine_number INT NOT NULL,
    start_time DATETIME NOT NULL,
    end_time DATETIME NOT NULL,
    user_name VARCHAR(100) NOT NULL
);
```

MySQL이 실행 중이 아니어도 프로그램은 메모리 기반으로 동작합니다.
