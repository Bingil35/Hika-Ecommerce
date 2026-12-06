# Hika Ecommerce

## Cấu trúc project

```text
.
├── .mvn/wrapper/        # Cấu hình Maven Wrapper
├── mvnw                # Wrapper cho Linux/macOS
├── mvnw.cmd            # Wrapper cho Windows
├── pom.xml             # Parent POM và danh sách module
├── .github/workflows/  # CI build và test
├── contracts/          # OpenAPI, event schemas và contract tests
├── libs/               # Error/correlation và adapter kỹ thuật dùng chung
├── infra/              # Dockerfile, Compose và scripts local
└── services/
    ├── gateway/        # API Gateway
    ├── identity/       # Tài khoản và phân quyền
    ├── marketplace/    # Gian hàng, sản phẩm và tồn kho
    ├── commerce/       # Giỏ hàng và đơn hàng
    ├── payment/        # Thanh toán
    ├── intelligence/   # Tìm kiếm và AI
    └── notification/   # Thông báo
```

## Chuẩn bị môi trường

- JDK 25.
- Git.
- Docker Engine Linux đang chạy và Docker Compose nếu dùng container.
- Cấu hình `JAVA_HOME` và JDK của IDE về Java 25.

Project sử dụng Maven Wrapper, không cần cài Maven riêng. Lần build đầu cần kết nối Internet để tải dependency.

Các lệnh bên dưới chạy tại thư mục gốc bằng PowerShell. Trên Linux/macOS, thay `.\mvnw.cmd` bằng `./mvnw`.

## Build

```powershell
.\mvnw.cmd clean package
```

Định dạng Java trước khi build nếu Spotless báo lỗi:

```powershell
.\mvnw.cmd spotless:apply
```

## Test

```powershell
.\mvnw.cmd test
```

## Docker local

[Build, chạy và kiểm tra containers](infra/local/README.md).
