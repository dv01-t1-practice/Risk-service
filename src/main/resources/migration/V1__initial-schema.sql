CREATE TYPE scenario_status AS ENUM ('CREATED', 'PARSING', 'CALCULATING', 'CALCULATED');
CREATE TYPE risk_metric_type AS ENUM ('DV01');

CREATE TABLE scenarios(
    id         UUID            PRIMARY KEY,
    name       VARCHAR         NOT NULL,
    owner_id   UUID            NOT NULL,
    status     scenario_status NOT NULL,
    updated_at TIMESTAMP       NOT NULL,

    CONSTRAINT uq_scenario_name_per_user UNIQUE (name, owner_id)
);

CREATE TABLE hypothetical_trades(
    id            UUID             PRIMARY KEY,
    scenario_id   UUID             NOT NULL REFERENCES scenarios(id),
    isin          VARCHAR          NOT NULL,
    position_size NUMERIC          NOT NULL,
    risk_metric   risk_metric_type NOT NULL,
    calculated_at TIMESTAMP,

    CONSTRAINT methodology_per_isin_in_scenario UNIQUE (scenario_id, isin, methodology)
);

CREATE TABLE calculated_risk_metrics(
    id                        UUID      PRIMARY KEY,
    hypothetical_trade_id     UUID      NOT NULL REFERENCES hypothetical_trades(id),
    instrument_name           VARCHAR   NOT NULL,
    current_fair_value_rubles NUMERIC   NOT NULL,
    fix_rate_to_rubles        NUMERIC   NOT NULL,
    fix_rate_as_of            TIMESTAMP NOT NULL,
    applied_convexity         NUMERIC   NOT NULL,
    result_concurrency        VARCHAR   NOT NULL,
    calculated_risk_metic     NUMERIC   NOT NULL,
);