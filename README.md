# Battle Area backend

Backend Java cho game Battle Arena, khởi tạo với Spring Boot và Maven. Dự án đã có dependency WebSocket; endpoint, quản lý phòng và logic game sẽ được phát triển tiếp.

## Yêu cầu

- JDK 17 trở lên
- Maven 3.6.3 trở lên

## Chạy ứng dụng

```powershell
mvn spring-boot:run
```

Server mặc định chạy tại `http://localhost:8080`. Có thể đổi cổng qua biến môi trường `SERVER_PORT`.

Chạy kiểm thử và đóng gói:

```powershell
mvn test
mvn package
java -jar target/battle-area-be-0.1.0-SNAPSHOT.jar
```

## Cấu trúc

- `network`: kết nối WebSocket, session và message.
- `room`: quản lý phòng và command.
- `game`: game loop, luật chơi và va chạm.
- `model`: người chơi, projectile và trạng thái game.
- `src/test/java`: kiểm thử ứng dụng.
