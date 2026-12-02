# Battle Area backend

Backend Java cho game Battle Arena, khởi tạo với Spring Boot và Maven. Dự án có service quản lý phòng trong bộ nhớ và dependency WebSocket; endpoint và logic game sẽ được phát triển tiếp.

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
- `exception`: các lỗi nghiệp vụ của game và phòng chơi.
- `dto`: dữ liệu request, response và message WebSocket.
- `game`: game loop, luật chơi và va chạm.
- `model`: trạng thái phòng, người chơi và trận đấu.
- `src/test/java`: kiểm thử ứng dụng.

`RoomService` hỗ trợ tạo, tìm, vào, rời phòng và thay đổi trạng thái sẵn sàng. Phòng chỉ tồn tại trong bộ nhớ và mất khi ứng dụng khởi động lại. Endpoint và logic game chưa được triển khai; server sẽ quyết định trạng thái game.
