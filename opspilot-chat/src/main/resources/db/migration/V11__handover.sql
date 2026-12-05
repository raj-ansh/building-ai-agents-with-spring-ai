-- Chapter 23: messages that a person answers, while the agent is not yet
-- live for that customer. With shadow mode on, the agent's draft and the
-- tools it wanted are kept next to the message; staff mark whether they
-- would have sent the draft.
CREATE TABLE handover (
    id           BIGSERIAL   PRIMARY KEY,
    customer_id  BIGINT      NOT NULL,
    message      TEXT        NOT NULL,
    draft        TEXT,
    wanted_tools TEXT,
    model        TEXT,
    fit_to_send  BOOLEAN,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX handover_customer ON handover (customer_id);
