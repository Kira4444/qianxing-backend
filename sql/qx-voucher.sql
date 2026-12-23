SET NAMES utf8mb4;
CREATE TABLE qx_voucher (
 digest CHAR(64) PRIMARY KEY,
 suffix CHAR(6) NOT NULL,
 batch_id CHAR(16) NOT NULL,
 item_id INT NOT NULL,
 title VARCHAR(80) NOT NULL,
 cents INT NOT NULL,
 created BIGINT NOT NULL,
 expires BIGINT NOT NULL,
 disabled BIGINT,
 used_at BIGINT,
 order_no VARCHAR(32) UNIQUE
);
CREATE INDEX qx_batch ON qx_voucher(batch_id,created);
CREATE INDEX qx_issue ON qx_voucher(created);
