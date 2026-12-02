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

- `config`: cấu hình Spring và kết nối.
- `websocket`: xử lý kết nối, session và gửi nhận message WebSocket.
- `service`: điều phối phòng và trận đấu.
- `dto`: dữ liệu request, response và message WebSocket.
- `game`: game loop, luật chơi và va chạm.
- `model`: trạng thái phòng, người chơi và trận đấu.
- `src/test/java`: kiểm thử ứng dụng.

Các package hiện là bộ khung; endpoint và logic game chưa được triển khai. MVP dự kiến lưu trạng thái phòng và trận trong bộ nhớ, với server quyết định trạng thái game.
