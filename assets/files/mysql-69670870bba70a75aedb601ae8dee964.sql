-- NeigeEngine 的每玩家命名槽位表。
CREATE TABLE IF NOT EXISTS `{prefix}_slot`
(
    `uuid`      BINARY(16)   NOT NULL,
    `container` VARCHAR(64)  NOT NULL,
    `slot`      INT          NOT NULL,
    `item`      BLOB         NULL DEFAULT NULL,
    `amount`    INT UNSIGNED NOT NULL,
    PRIMARY KEY (`uuid`, `container`, `slot`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4;
