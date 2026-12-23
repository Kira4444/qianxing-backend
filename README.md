# 千星研究所后端

[前端仓库](https://github.com/Kira4444/qianxing-frontend) 与本仓库分别克隆为同级 frontend 和 backend。前端独立运行。

## 开发环境

在本仓库根目录首次执行 ./init-dev.ps1 创建 .env。已有 .env 时会停止。其他系统可以复制 .env.example 并为每一项填入单独生成的 64 位随机十六进制值。请备份 .env，勿上传或随意更换。

使用 Docker Compose v2。以下两种方式任选一种。

### IDEA 调试

运行 docker compose up -d --wait 启动 MySQL、Redis。用 JDK 17 打开根 pom.xml，运行 ruoyi-admin 的 com.ruoyi.RuoYiApplication。工作目录为后端仓库根目录。Program arguments 填入下行。

    --spring.config.additional-location=file:./dev.yml

命令行可使用 Maven 3.9 执行以下命令。

    mvn -pl ruoyi-admin -am package
    java -jar ruoyi-admin/target/ruoyi-admin.jar --spring.config.additional-location=file:./dev.yml

### Docker 中运行 Java

关闭 IDEA 中运行的 Java 应用，执行以下命令。改动 Java 后重新构建。

    docker compose --profile api up -d --build

切回 IDEA 时在 Docker Desktop 停止 qianxing-dev 的 api 服务，保留数据库和缓存。

### 连接参数

接口 http://127.0.0.1:8080/qx/catalog 。MySQL 8.4 在 127.0.0.1:13326，库名和用户均为 qianxing。Redis 在 127.0.0.1:16399。初始化 SQL 仅对新数据卷生效。已有卷请保留原密码和签名密钥。开发库含若依示例账户，请修改默认密码，勿公开开发端口或直接用于生产。

[若依原始说明](README-RuoYi.md)
