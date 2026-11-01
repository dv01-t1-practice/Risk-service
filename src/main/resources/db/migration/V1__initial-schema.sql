CREATE TYPE scenario_status AS ENUM ('CREATED', 'PARSING', 'CALCULATED');
CREATE TYPE risk_metric_type AS ENUM ('DV01');

CREATE TABLE scenario(
    id         UUID            PRIMARY KEY,
    owner_id   UUID            NOT NULL,
    name       VARCHAR         NOT NULL,
    status     scenario_status NOT NULL,
    updated_at TIMESTAMP       NOT NULL,

    CONSTRAINT unique_scenario_name_per_owner UNIQUE (name, owner_id)
);

CREATE TABLE hypothetical_trade(
    id            UUID    PRIMARY KEY,
    scenario_id   UUID    NOT NULL REFERENCES scenario(id),
    isin          VARCHAR NOT NULL,
    position_size INTEGER NOT NULL,

    CONSTRAINT unique_isin_per_scenario UNIQUE (isin, scenario_id)
);

CREATE TABLE risk_metric(
    id                    UUID             PRIMARY KEY,
    hypothetical_trade_id UUID             NOT NULL,
    type                  risk_metric_type NOT NULL,

    CONSTRAINT unique_type_per_hypothetical_trade UNIQUE (type, hypothetical_trade_id)
);

CREATE TABLE risk_metric_calculation_result(
    risk_metric_id         UUID      PRIMARY KEY REFERENCES risk_metric(id),
    instrument_snapshot_id UUID      NOT NULL,
    calculated_risk_metric NUMERIC   NOT NULL,
    calculated_at          TIMESTAMP NOT NULL
);

CREATE TABLE dv01_calculation_result_details(
    risk_metric_calculation_result_id UUID    PRIMARY KEY REFERENCES risk_metric_calculation_result(id),
    fair_value_in_rubles              NUMERIC NOT NULL,
    applied_convexity                 NUMERIC NOT NULL,
    applied_modified_duration         NUMERIC NOT NULL
);