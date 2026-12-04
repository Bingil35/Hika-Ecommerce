# Executable contracts

## Cấu trúc

- [openapi/](openapi/): API public/internal Identity, Marketplace và lỗi chung.
- [events/](events/): event envelope và account.suspended v1.
- [schemas/](schemas/): error response schema.
- [fixtures/](fixtures/): dữ liệu kiểm thử hợp lệ/không hợp lệ.

## Build và test

Yêu cầu JDK 25. Chạy từ root bằng Maven Wrapper:

```powershell
.\mvnw.cmd verify
```

## Trạng thái

- Đã có kiểm tra OpenAPI, JSON Schema, fixtures và runtime error DTO.
- API nghiệp vụ/event còn draft; chưa có auth/catalog controller hoặc Kafka publisher.
- Tiếp theo: hoàn thiện auth contract sau ADR-009 và bổ sung provider/consumer tests khi triển khai service.
