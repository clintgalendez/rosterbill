-- Events waiting to be published. Rows are written in the transaction that causes the event.
CREATE TABLE outbox_event (
    id           uuid PRIMARY KEY,
    topic        text NOT NULL,
    message_key  text NOT NULL,
    payload      jsonb NOT NULL,
    created_at   timestamptz NOT NULL DEFAULT now(),
    published_at timestamptz
);

-- The relay polls for pending rows, which are a tiny part of the table.
CREATE INDEX outbox_event_pending ON outbox_event (created_at, id) WHERE published_at IS NULL;
