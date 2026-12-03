DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_user_mfa;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_tenant;

CREATE TABLE sys_tenant (
    id             BIGINT       NOT NULL PRIMARY KEY,
    code           VARCHAR(50)  NOT NULL UNIQUE,
    name           VARCHAR(100) NOT NULL,
    status         INT          NOT NULL DEFAULT 1,
    isolation_mode VARCHAR(20)  NOT NULL DEFAULT 'SHARED',
    db_name        VARCHAR(64)  NULL,
    db_secret_ref  VARCHAR(128) NULL,
    require_mfa    TINYINT      NOT NULL DEFAULT 0,
    expire_at      DATE         NULL,
    deleted_at     TIMESTAMP    NULL
);

CREATE TABLE sys_user (
    id            BIGINT       NOT NULL PRIMARY KEY,
    tenant_id     BIGINT       NOT NULL,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    status        TINYINT      NOT NULL DEFAULT 1,
    last_login_at TIMESTAMP    NULL,
    last_login_ip VARCHAR(64)  NULL,
    updated_at    TIMESTAMP    NULL,
    deleted_at    TIMESTAMP    NULL,
    version       INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_role (
    id         BIGINT      NOT NULL PRIMARY KEY,
    tenant_id  BIGINT      NOT NULL,
    code       VARCHAR(64) NOT NULL,
    name       VARCHAR(64) NOT NULL,
    data_scope VARCHAR(20) NOT NULL DEFAULT 'SELF',
    sort       INT         NOT NULL DEFAULT 0,
    status     TINYINT     NOT NULL DEFAULT 1,
    deleted_at TIMESTAMP   NULL
);

CREATE TABLE sys_user_role (
    tenant_id BIGINT NOT NULL,
    user_id   BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE sys_user_mfa (
    id             BIGINT       NOT NULL PRIMARY KEY,
    tenant_id      BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    secret         VARCHAR(255) NOT NULL,
    enabled        TINYINT      NOT NULL DEFAULT 0,
    recovery_codes TEXT         NULL,
    confirmed_at   TIMESTAMP    NULL,
    updated_at     TIMESTAMP    NULL,
    deleted_at     TIMESTAMP    NULL,
    version        INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_login_log (
    id         BIGINT       NOT NULL PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    username   VARCHAR(64)  NOT NULL,
    ip         VARCHAR(64)  NULL,
    ua         VARCHAR(500) NULL,
    success    TINYINT      NOT NULL DEFAULT 1,
    message    VARCHAR(255) NULL,
    created_at TIMESTAMP    NOT NULL
);

INSERT INTO sys_tenant (id, code, name, status, isolation_mode, require_mfa)
VALUES (1, 'default', '默认租户', 1, 'SHARED', 0);
