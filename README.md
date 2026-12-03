# Hika Ecommerce

## Cấu trúc project

```text
.
├── .mvn/wrapper/        # Cấu hình Maven Wrapper
├── mvnw                # Wrapper cho Linux/macOS
├── mvnw.cmd            # Wrapper cho Windows
├── pom.xml             # Parent POM và danh sách module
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
- Cấu hình `JAVA_HOME` và JDK của IDE về Java 25.

Project sử dụng Maven Wrapper, không cần cài Maven riêng. Lần build đầu cần kết nối Internet để tải dependency.

Các lệnh bên dưới chạy tại thư mục gốc bằng PowerShell. Trên Linux/macOS, thay `.\mvnw.cmd` bằng `./mvnw`.

## Build

```powershell
.\mvnw.cmd clean package
```

## Test

```powershell
.\mvnw.cmd test
```
