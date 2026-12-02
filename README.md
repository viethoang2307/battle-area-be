# Battle Area backend

Backend Java cho game Battle Arena, khởi tạo với Spring Boot và Maven. Dự án có service quản lý phòng trong bộ nhớ và endpoint WebSocket đăng ký người chơi; các lệnh phòng và logic game sẽ được phát triển tiếp.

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

`RoomService` hỗ trợ tạo, tìm, vào, rời phòng và thay đổi trạng thái sẵn sàng. Phòng chỉ tồn tại trong bộ nhớ và mất khi ứng dụng khởi động lại. Các lệnh phòng chưa được kết nối với WebSocket; server sẽ quyết định trạng thái game.

## WebSocket

Kết nối đến `ws://localhost:8080/ws` và gửi một text message JSON:

```json
{"type":"REGISTER","payload":{"displayName":"Alice"}}
```

Tên phải có từ 1 đến 40 ký tự và không được chỉ chứa khoảng trắng. Server trả về `{"type":"REGISTERED","payload":{"playerId":"..."}}` với ID do server tạo. Mỗi kết nối chỉ đăng ký một lần; khi ngắt kết nối, đăng ký bị xóa. Kết nối mới sẽ nhận ID mới.

Message sai trả về `{"type":"ERROR","payload":{"code":"...","message":"..."}}`. Các mã lỗi hiện có: `INVALID_MESSAGE`, `INVALID_DISPLAY_NAME`, `UNKNOWN_TYPE`, `ALREADY_REGISTERED`. Chỉ hỗ trợ `REGISTER`; chưa có xác thực hoặc lệnh phòng. Cấu hình hiện dùng chính sách same-origin mặc định của Spring cho client trình duyệt.
