# Battle Area backend

Backend Java cho game Battle Arena, khởi tạo với Spring Boot và Maven. Dự án có service quản lý phòng trong bộ nhớ và WebSocket cho phòng chờ; logic game sẽ được phát triển tiếp.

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

`RoomService` hỗ trợ tạo, tìm, vào, rời phòng và thay đổi trạng thái sẵn sàng. Phòng chỉ tồn tại trong bộ nhớ và mất khi ứng dụng khởi động lại. Logic bắt đầu trận và game chưa được triển khai.

## WebSocket

Kết nối đến `ws://localhost:8080/ws` và gửi một text message JSON:

```json
{"type":"REGISTER","payload":{"displayName":"Alice"}}
```

Tên phải có từ 1 đến 40 ký tự và không được chỉ chứa khoảng trắng. Server trả về `{"type":"REGISTERED","payload":{"playerId":"..."}}` với ID do server tạo. Mỗi kết nối chỉ đăng ký một lần; khi ngắt kết nối, đăng ký bị xóa. Kết nối mới sẽ nhận ID mới.

Sau khi đăng ký, gửi lệnh tạo phòng với sức chứa là số nguyên ít nhất 2:

```json
{"type":"CREATE_ROOM","payload":{"maxPlayers":4}}
```

Server trả `ROOM_CREATED` với `payload` là trạng thái phòng gồm `id`, `hostPlayerId`, `players`, `maxPlayers`, `status` và `gameState`. Người tạo là thành viên đầu tiên và là chủ phòng. Khi kết nối đóng, người tạo rời phòng; phòng trống được xóa.

Sau đó client có thể gửi:

```json
{"type":"JOIN_ROOM","payload":{"roomId":"ma-phong"}}
{"type":"SET_READY","payload":{"ready":true}}
{"type":"LEAVE_ROOM"}
```

Khi vào phòng hoặc thay đổi sẵn sàng, mọi thành viên nhận `ROOM_UPDATED` với trạng thái phòng trong `payload`. Khi rời phòng, client nhận `ROOM_LEFT` với `payload.roomId`; các thành viên còn lại nhận `ROOM_UPDATED`. Ngắt kết nối cũng làm người chơi rời phòng chờ và thông báo các thành viên còn lại. Chủ phòng được chuyển cho người còn lại vào sớm nhất; phòng trống được xóa.

Message sai trả về `{"type":"ERROR","payload":{"code":"...","message":"..."}}`. Các mã lỗi gồm `INVALID_MESSAGE`, `INVALID_DISPLAY_NAME`, `UNKNOWN_TYPE`, `ALREADY_REGISTERED`, `NOT_REGISTERED`, `NOT_IN_ROOM` và các mã lỗi từ `RoomService` như `ROOM_NOT_FOUND`, `ROOM_FULL`, `INVALID_ARGUMENT`, `PLAYER_ALREADY_IN_ROOM`. Chưa có xác thực; cấu hình hiện dùng chính sách same-origin mặc định của Spring cho client trình duyệt.
