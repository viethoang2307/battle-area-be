# Battle Area backend

Project Java cho game Battle Arena. Đây là bộ khung ban đầu; chưa có server WebSocket hoặc logic game.

## Cấu trúc

- `network`: kết nối WebSocket, session và message.
- `room`: quản lý phòng và command.
- `game`: game loop, luật chơi và va chạm.
- `model`: người chơi, projectile và trạng thái game.
- `src/test/java`: nơi đặt kiểm thử.

## Chạy thử

Cần JDK 17 trở lên. Nếu đã cài Maven, chạy `mvn compile`. Hiện chưa chọn framework WebSocket; việc lựa chọn và bổ sung dependency sẽ thực hiện ở bước tiếp theo.

Không cần Maven để thử bộ khung:

```powershell
javac -d target/classes src/main/java/dev/battlearena/Application.java
java -cp target/classes dev.battlearena.Application
```

