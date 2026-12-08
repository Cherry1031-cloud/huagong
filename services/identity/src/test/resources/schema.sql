DROP TABLE IF EXISTS sys_permission_change;
DROP TABLE IF EXISTS sys_role_template;
DROP TABLE IF EXISTS sys_permission_template_item;
DROP TABLE IF EXISTS sys_permission_template;
DROP TABLE IF EXISTS sys_role_menu;
DROP TABLE IF EXISTS sys_role_dept;
DROP TABLE IF EXISTS sys_role_company;
DROP TABLE IF EXISTS sys_company;
DROP TABLE IF EXISTS sys_menu;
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
    real_name     VARCHAR(64)  NULL,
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
    remark     VARCHAR(255) NULL,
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

CREATE TABLE sys_menu (
    id         BIGINT       NOT NULL PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    parent_id  BIGINT       NOT NULL DEFAULT 0,
    route_name VARCHAR(64)  NOT NULL,
    title      VARCHAR(64)  NOT NULL,
    type       CHAR(1)      NOT NULL DEFAULT 'C',
    path       VARCHAR(200) NOT NULL DEFAULT '',
    component  VARCHAR(200) NOT NULL DEFAULT '',
    permission VARCHAR(100) NULL,
    sort       INT          NOT NULL DEFAULT 0,
    visible    TINYINT      NOT NULL DEFAULT 1,
    keep_alive TINYINT      NOT NULL DEFAULT 1,
    constant   TINYINT      NOT NULL DEFAULT 0,
    status     TINYINT      NOT NULL DEFAULT 1,
    deleted_at TIMESTAMP    NULL
);

CREATE TABLE sys_role_menu (
    tenant_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    menu_id   BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, role_id, menu_id)
);

CREATE TABLE sys_role_dept (
    tenant_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    dept_id   BIGINT NOT NULL,
    PRIMARY KEY (tenant_id, role_id, dept_id)
);

CREATE TABLE sys_company (
    id         BIGINT       NOT NULL PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    code       VARCHAR(64)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    sort       INT          NOT NULL DEFAULT 0,
    status     TINYINT      NOT NULL DEFAULT 1,
    is_default TINYINT      NOT NULL DEFAULT 0,
    deleted_at TIMESTAMP    NULL
);

CREATE TABLE sys_role_company (
    tenant_id  BIGINT NOT NULL,
    role_id    BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, company_id)
);

CREATE TABLE sys_permission_template (
    id         BIGINT       NOT NULL PRIMARY KEY,
    tenant_id  BIGINT       NOT NULL,
    code       VARCHAR(50)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    scope_type VARCHAR(20)  NOT NULL DEFAULT 'ROLE',
    status     TINYINT      NOT NULL DEFAULT 1,
    remark     VARCHAR(500) NULL,
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at TIMESTAMP    NULL,
    version    INT          NOT NULL DEFAULT 0
);

CREATE TABLE sys_permission_template_item (
    id          BIGINT       NOT NULL PRIMARY KEY,
    tenant_id   BIGINT       NOT NULL,
    template_id BIGINT       NOT NULL,
    item_type   VARCHAR(20)  NOT NULL,
    item_value  VARCHAR(100) NOT NULL
);

CREATE TABLE sys_role_template (
    tenant_id   BIGINT    NOT NULL,
    role_id     BIGINT    NOT NULL,
    template_id BIGINT    NOT NULL,
    applied_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (tenant_id, role_id)
);

CREATE TABLE sys_permission_change (
    id          BIGINT       NOT NULL PRIMARY KEY,
    tenant_id   BIGINT       NOT NULL,
    target_type VARCHAR(30)  NOT NULL,
    target_id   VARCHAR(64)  NOT NULL,
    actor_id    BIGINT       NULL,
    action      VARCHAR(50)  NOT NULL,
    before_json MEDIUMTEXT   NULL,
    after_json  MEDIUMTEXT   NULL,
    ip          VARCHAR(64)  NULL,
    ua          VARCHAR(500) NULL,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
