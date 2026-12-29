# Networking Project — Ứng dụng Chat (Java Socket + Web UI)

Ứng dụng chat client–server sử dụng Java TCP Socket ở Backend kết hợp cầu nối HTTP (`com.sun.net.httpserver.HttpServer`) và giao diện HTML/CSS/JS thuần ở Frontend.

## Tính năng chính
- Đăng ký / Đăng nhập tài khoản (`LOGIN`, `REGISTER`).
- Theo dõi danh sách tài khoản đang online theo thời gian thực (tự loại bỏ khi đăng xuất/đóng tab bằng `LOGOUT` + heartbeat 3 giây / timeout 10 giây).
- Chat 1-1 và lưu trữ lịch sử tin nhắn bền vững.
- Tạo nhóm chat, đồng bộ danh sách nhóm và nhắn tin trong nhóm (hiển thị tên người gửi).
- Gửi, xem trước ảnh và tải file (tối đa **10 MB**); file gốc lưu riêng trong `backend/server/db/files/` và chỉ lưu đường dẫn trong `messages.txt`.

## Yêu cầu môi trường
- **JDK 21+** (`java` và `javac` đã có sẵn trong `PATH`).
- Không cần cài thêm thư viện hay framework bên ngoài.

## Cấu trúc thư mục chính
```text
Networking project/
├── backend/
│   └── server/
│       ├── Server.java                # TCP Socket Server (port 8080)
│       ├── Controller.java            # Xử lý nghiệp vụ
│       ├── Model/                     # Client, Message, Conversation, Conversation_member
│       ├── dto/                       # Các DTO request/response
│       ├── dbHelper/                  # ClientDbHelper, MessageDbHelper, GroupDbHelper
│       └── db/
│           ├── config.txt             # Bộ đếm ID tài khoản
│           ├── client.txt             # Danh sách tài khoản
│           ├── messages.txt           # Lịch sử tin nhắn & đường dẫn file
│           ├── conversations.txt      # Danh sách nhóm chat
│           ├── conversation_members.txt # Thành viên từng nhóm
│           └── files/                 # Thư mục lưu file gốc đã gửi
└── frontend/
    ├── Client.java                    # Cầu nối HTTP (port 3000) -> TCP Socket (port 8080)
    ├── Login.html                     # Giao diện đăng nhập / đăng ký
    ├── main.html                      # Giao diện chat 1-1, nhóm & gửi file
    └── dto/
        └── RequestLoginDto.java
```

## Hướng dẫn biên dịch và khởi động

> **Lưu ý:** Chạy tất cả các lệnh bên dưới tại **thư mục gốc của project** (`Networking project`), để các đường dẫn tương đối (`backend/server/db/...` và `frontend/...`) hoạt động chính xác.

### Bước 1: Biên dịch Backend và Frontend
Mở PowerShell tại thư mục gốc `Networking project` và chạy:

```powershell
javac -d out -sourcepath . backend\server\Server.java
javac -d out -sourcepath . frontend\Client.java
```

*(Các file `.class` sẽ được xuất gọn vào thư mục `out/`.)*

### Bước 2: Khởi động Backend (Terminal 1)
```powershell
java -cp out backend.server.Server
```
Server TCP lắng nghe tại `127.0.0.1:8080`.

### Bước 3: Khởi động Frontend (Terminal 2)
Mở thêm một cửa sổ PowerShell mới tại thư mục gốc `Networking project` và chạy:

```powershell
java -cp out frontend.Client
```
Khi chạy thành công, terminal sẽ hiển thị:
```text
Client bridge running at http://127.0.0.1:3000/Login.html
```

### Bước 4: Mở ứng dụng trên trình duyệt
Truy cập địa chỉ:
- `http://127.0.0.1:3000/Login.html`

> **Mẹo kiểm thử nhiều tài khoản:** Mở thêm 1 cửa sổ trình duyệt ẩn danh (hoặc trình duyệt khác) cùng truy cập `http://127.0.0.1:3000/Login.html` rồi đăng nhập bằng tài khoản khác để thử chat 1-1, tạo nhóm và gửi file giữa các tài khoản.

## Lưu ý & Xử lý lỗi thường gặp
- **Không chạy bằng `java .\backend\server\Server.java`:** Lệnh này trên Java 21 chỉ chạy 1 file lẻ và không tự biên dịch các class ở package khác. Hãy dùng `javac -d out -sourcepath . ...` rồi chạy bằng `java -cp out ...` như hướng dẫn trên.
- **Sau khi sửa code `.java`:** Bấm `Ctrl + C` ở terminal đang chạy, chạy lại lệnh `javac` tương ứng ở Bước 1, rồi khởi động lại. *(Chỉ sửa file `.html` thì chỉ cần refresh trình duyệt.)*
- **Chạy sai thư mục gốc:** Nếu chạy `java` từ bên trong `backend/` hoặc `frontend/`, ứng dụng sẽ không tìm thấy `backend/server/db/` và `frontend/Login.html`.
- **Reset dữ liệu tài khoản:** Nếu xóa dữ liệu trong `backend/server/db/client.txt`, hãy đảm bảo file `backend/server/db/config.txt` vẫn chứa một số nguyên (ví dụ `0`).
- **Lỗi xung đột cổng (`Address already in use`):** Kiểm tra và tắt tiến trình cũ đang chiếm cổng `8080` (Backend) hoặc `3000` (Frontend) trước khi khởi động lại.
