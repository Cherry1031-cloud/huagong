-- Minimal control-plane schema for MySQL integration tests. Only the tables
-- tenant provisioning, login and backup read from the control plane.

DROP TABLE IF EXISTS sys_user_company;
DROP TABLE IF EXISTS sys_role_dept;
DROP TABLE IF EXISTS sys_role_menu;
DROP TABLE IF EXISTS sys_dict_item;
DROP TABLE IF EXISTS sys_dict_type;
DROP TABLE IF EXISTS sys_config;
DROP TABLE IF EXISTS sys_number_rule;
DROP TABLE IF EXISTS fin_commission_rule;
DROP TABLE IF EXISTS fin_account;
DROP TABLE IF EXISTS sys_company;
DROP TABLE IF EXISTS sys_menu;
DROP TABLE IF EXISTS sys_post;
DROP TABLE IF EXISTS sys_dept;
DROP TABLE IF EXISTS sys_login_log;
DROP TABLE IF EXISTS sys_user_mfa;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_tenant;

CREATE TABLE sys_tenant (
    id             BIGINT       NOT NULL,
    code           VARCHAR(50)  NOT NULL,
    name           VARCHAR(100) NOT NULL,
    plan           VARCHAR(20)  NOT NULL DEFAULT 'STANDARD',
    max_users      INT          NOT NULL DEFAULT 50,
    logo_url       VARCHAR(500) NULL,
    theme_color    VARCHAR(20)  NULL,
    domain         VARCHAR(200) NULL,
    billing_email  VARCHAR(128) NULL,
    billing_phone  VARCHAR(32)  NULL,
    auto_renew     TINYINT      NOT NULL DEFAULT 0,
    auto_charge    TINYINT      NOT NULL DEFAULT 0,
    payment_customer_id VARCHAR(128) NULL,
    require_mfa    TINYINT      NOT NULL DEFAULT 0,
    status         INT          NOT NULL DEFAULT 1,
    isolation_mode VARCHAR(20)  NOT NULL DEFAULT 'SHARED',
    db_name        VARCHAR(64)  NULL,
    db_secret_ref  VARCHAR(128) NULL,
    expire_at      DATE         NULL,
    remark         VARCHAR(500) NULL,
    created_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at     DATETIME(3)  NULL,
    version        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_tenant_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_user (
    id            BIGINT       NOT NULL,
    tenant_id     BIGINT       NOT NULL,
    username      VARCHAR(64)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    real_name     VARCHAR(64)  NULL,
    nickname      VARCHAR(64)  NULL,
    phone         VARCHAR(32)  NULL,
    email         VARCHAR(128) NULL,
    avatar        VARCHAR(255) NULL,
    dept_id       BIGINT       NULL,
    post_id       BIGINT       NULL,
    status        TINYINT      NOT NULL DEFAULT 1,
    last_login_at DATETIME(3)  NULL,
    last_login_ip VARCHAR(64)  NULL,
    created_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at    DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at    DATETIME(3)  NULL,
    version       INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_tenant_username (tenant_id, username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_role (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    code       VARCHAR(64) NOT NULL,
    name       VARCHAR(64) NOT NULL,
    data_scope VARCHAR(20) NOT NULL DEFAULT 'SELF',
    sort       INT         NOT NULL DEFAULT 0,
    status     TINYINT     NOT NULL DEFAULT 1,
    remark     VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_user_role (
    tenant_id  BIGINT NOT NULL,
    user_id    BIGINT NOT NULL,
    role_id    BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_user_mfa (
    id             BIGINT       NOT NULL,
    tenant_id      BIGINT       NOT NULL,
    user_id        BIGINT       NOT NULL,
    secret         VARCHAR(255) NOT NULL,
    enabled        TINYINT      NOT NULL DEFAULT 0,
    recovery_codes TEXT         NULL,
    confirmed_at   DATETIME     NULL,
    created_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at     DATETIME     NULL,
    version        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_login_log (
    id         BIGINT       NOT NULL,
    tenant_id  BIGINT       NOT NULL,
    username   VARCHAR(64)  NOT NULL,
    ip         VARCHAR(64)  NULL,
    ua         VARCHAR(500) NULL,
    success    TINYINT      NOT NULL DEFAULT 1,
    message    VARCHAR(255) NULL,
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_dept (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    parent_id  BIGINT      NOT NULL DEFAULT 0,
    name       VARCHAR(64) NOT NULL,
    code       VARCHAR(64) NOT NULL,
    leader     VARCHAR(64) NULL,
    sort       INT         NOT NULL DEFAULT 0,
    status     TINYINT     NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_post (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    code       VARCHAR(64) NOT NULL,
    name       VARCHAR(64) NOT NULL,
    sort       INT         NOT NULL DEFAULT 0,
    status     TINYINT     NOT NULL DEFAULT 1,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_menu (
    id               BIGINT       NOT NULL,
    tenant_id        BIGINT       NOT NULL,
    parent_id        BIGINT       NOT NULL DEFAULT 0,
    route_name       VARCHAR(64)  NOT NULL,
    title            VARCHAR(64)  NOT NULL,
    type             CHAR(1)      NOT NULL DEFAULT 'C',
    path             VARCHAR(200) NOT NULL DEFAULT '',
    component        VARCHAR(200) NOT NULL DEFAULT '',
    redirect         VARCHAR(200) NULL,
    permission       VARCHAR(100) NULL,
    icon             VARCHAR(100) NULL,
    sort             INT          NOT NULL DEFAULT 0,
    visible          TINYINT      NOT NULL DEFAULT 1,
    keep_alive       TINYINT      NOT NULL DEFAULT 1,
    constant         TINYINT      NOT NULL DEFAULT 0,
    status           TINYINT      NOT NULL DEFAULT 1,
    platform_managed TINYINT      NOT NULL DEFAULT 0,
    platform_only    TINYINT      NOT NULL DEFAULT 0,
    created_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at       DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at       DATETIME(3)  NULL,
    version          INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_role_menu (
    tenant_id  BIGINT NOT NULL,
    role_id    BIGINT NOT NULL,
    menu_id    BIGINT NOT NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    PRIMARY KEY (role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_role_dept (
    tenant_id BIGINT NOT NULL,
    role_id   BIGINT NOT NULL,
    dept_id   BIGINT NOT NULL,
    PRIMARY KEY (role_id, dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_dict_type (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    type       VARCHAR(64) NOT NULL,
    name       VARCHAR(64) NOT NULL,
    status     TINYINT     NOT NULL DEFAULT 1,
    remark     VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_dict_item (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    type       VARCHAR(64) NOT NULL,
    label      VARCHAR(64) NOT NULL,
    value      VARCHAR(64) NOT NULL,
    sort       INT         NOT NULL DEFAULT 0,
    color      VARCHAR(20) NULL,
    status     TINYINT     NOT NULL DEFAULT 1,
    remark     VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_config (
    id           BIGINT       NOT NULL,
    tenant_id    BIGINT       NOT NULL,
    config_key   VARCHAR(100) NOT NULL,
    config_value VARCHAR(500) NULL,
    remark       VARCHAR(255) NULL,
    created_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at   DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at   DATETIME(3)  NULL,
    version      INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_number_rule (
    id             BIGINT       NOT NULL,
    tenant_id      BIGINT       NOT NULL,
    code           VARCHAR(64)  NOT NULL,
    name           VARCHAR(100) NOT NULL,
    prefix         VARCHAR(20)  NOT NULL DEFAULT '',
    date_pattern   VARCHAR(20)  NOT NULL DEFAULT 'yyyyMMdd',
    seq_length     INT          NOT NULL DEFAULT 4,
    reset_cycle    VARCHAR(10)  NOT NULL DEFAULT 'DAILY',
    current_seq    BIGINT       NOT NULL DEFAULT 0,
    current_period VARCHAR(20)  NOT NULL DEFAULT '',
    status         TINYINT      NOT NULL DEFAULT 1,
    created_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at     DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at     DATETIME(3)  NULL,
    version        INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE fin_account (
    id         BIGINT      NOT NULL,
    tenant_id  BIGINT      NOT NULL,
    code       VARCHAR(32) NOT NULL,
    name       VARCHAR(64) NOT NULL,
    category   VARCHAR(20) NOT NULL,
    direction  VARCHAR(10) NOT NULL,
    parent_id  BIGINT      NULL,
    level      INT         NOT NULL DEFAULT 1,
    status     TINYINT     NOT NULL DEFAULT 1,
    remark     VARCHAR(255) NULL,
    created_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3) NULL,
    version    INT         NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE fin_commission_rule (
    id         BIGINT       NOT NULL,
    tenant_id  BIGINT       NOT NULL,
    name       VARCHAR(64)  NOT NULL,
    min_profit DECIMAL(18,2) NULL,
    max_profit DECIMAL(18,2) NULL,
    rate       DECIMAL(8,4) NOT NULL DEFAULT 0,
    status     TINYINT      NOT NULL DEFAULT 1,
    remark     VARCHAR(255) NULL,
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3)  NULL,
    version    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_company (
    id         BIGINT       NOT NULL,
    tenant_id  BIGINT       NOT NULL,
    code       VARCHAR(50)  NOT NULL,
    name       VARCHAR(100) NOT NULL,
    sort       INT          NOT NULL DEFAULT 0,
    status     TINYINT      NOT NULL DEFAULT 1,
    is_default TINYINT      NOT NULL DEFAULT 0,
    created_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    updated_at DATETIME(3)  NOT NULL DEFAULT CURRENT_TIMESTAMP(3),
    deleted_at DATETIME(3)  NULL,
    version    INT          NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_user_company (
    tenant_id  BIGINT NOT NULL,
    user_id    BIGINT NOT NULL,
    company_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, company_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
