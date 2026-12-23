SET NAMES utf8mb4;
CREATE TABLE qx_config (id INT PRIMARY KEY, rev INT NOT NULL, payload LONGTEXT NOT NULL);
INSERT INTO qx_config VALUES (1,0,'');
CREATE TABLE qx_orders (
 order_no VARCHAR(32) PRIMARY KEY, owner_hash CHAR(64) NOT NULL, created BIGINT NOT NULL,
 title VARCHAR(80) NOT NULL, channel VARCHAR(40) NOT NULL, cents INT NOT NULL,
 state VARCHAR(16) NOT NULL, result_json LONGTEXT NOT NULL, detail LONGTEXT NOT NULL,
 wx_id VARCHAR(64) UNIQUE, paid BIGINT, qr VARCHAR(512), next_check BIGINT DEFAULT 0,
 refund_ref VARCHAR(80) UNIQUE, refund_by VARCHAR(64), refunded BIGINT
);
CREATE INDEX qx_created ON qx_orders(created);
CREATE INDEX qx_owner ON qx_orders(owner_hash);
CREATE TABLE qx_visits (day_key CHAR(10), visitor CHAR(64), channel VARCHAR(40), PRIMARY KEY(day_key,visitor));
