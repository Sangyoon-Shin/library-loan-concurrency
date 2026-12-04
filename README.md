<div align="center">

# 도서 대출 시스템

여러 서버에서 동시에 대출해도 재고가 어긋나지 않는 도서 대출 서비스

![Java](https://img.shields.io/badge/Java_21-007396?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![JPA](https://img.shields.io/badge/JPA-59666C?style=flat-square&logo=hibernate&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-4479A1?style=flat-square&logo=mysql&logoColor=white)
![Testcontainers](https://img.shields.io/badge/Testcontainers-291A3F?style=flat-square)

| 기간 | 인원 |
|:---:|:---:|
| 2026.10 | 개인 |

</div>

## 개요

학부 DB 수업에서 Flask로 만든 도서 대여 과제를 Java와 Spring Boot로 다시 만들었습니다.
여러 사용자가 여러 서버로 동시에 접속하는 상황을 가정하고, 대출 로직을 단계별로 바꿔 가며 동시성 제어 방식을 비교했습니다.

## 실행

```bash
docker compose up -d --wait
./gradlew bootRun     # http://localhost:8080
```
