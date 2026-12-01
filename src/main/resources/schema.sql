-- =====================================================================
-- Lab 3. Physical database model
-- System: "Subscription-based access to learning content platform"
-- DBMS: PostgreSQL 15+
-- Matches the specification (lab 1): entities in section 5, statuses in
-- section 5, functional requirements in section 3.
--
-- Status convention (human terms from the spec <-> DB codes):
--   User:           active 'ACTIVE' / blocked 'BLOCKED'
--   Course:         draft 'DRAFT' / published 'PUBLISHED'
--   Material:       draft 'DRAFT' / published 'PUBLISHED' / archived 'ARCHIVED'
--   Subscription:   requested 'REQUESTED' / active 'ACTIVE' / expired 'EXPIRED' / cancelled 'CANCELLED'
--   Material type:  text 'TEXT' / document 'DOCUMENT' / video 'VIDEO'
--   Access:         free 'FREE' / paid 'PAID'
--
-- Integrity guarantees:
--   * a subscription end date is never before the start date;
--   * the "cancelled by" actor is set if and only if the subscription is cancelled;
--   * an active subscription always has both dates;
--   * a user has at most one pending (requested/active) subscription
--     per course (partial unique index);
--   * a review is always tied to exactly one course (materials are not
--     part of reviews — spec, item 14);
--   * rating is in the 1..5 range.
--
-- User notifications about expiring subscriptions (spec, item 13,
-- secondary feature) are built dynamically: a query of subscriptions
-- whose end date is close to the current date. No separate table needed.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Roles reference table (entity "Role" from the spec)
-- ---------------------------------------------------------------------
CREATE TABLE roles (
    id      bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name    varchar(30)  NOT NULL UNIQUE,   -- User / Author / Administrator
    rights  text         NOT NULL           -- list of rights granted by the role
);

COMMENT ON TABLE  roles                      IS 'User role (spec, section 5)';
COMMENT ON COLUMN roles.name                 IS 'Role name';
COMMENT ON COLUMN roles.rights               IS 'List of rights granted by the role';

-- ---------------------------------------------------------------------
-- Users (entity "User" from the spec)
-- ---------------------------------------------------------------------
CREATE TABLE users (
    id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    role_id       bigint       NOT NULL REFERENCES roles (id),
    login         varchar(50)  NOT NULL UNIQUE,
    password_hash varchar(100) NOT NULL,     -- password is stored only as a hash (NFR: security)
    full_name     varchar(100) NOT NULL,
    email         varchar(100) NOT NULL UNIQUE,
    status        varchar(15)  NOT NULL DEFAULT 'ACTIVE'
                  CHECK (status IN ('ACTIVE', 'BLOCKED')),   -- active / blocked
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  users                IS 'User (client, content author, administrator)';
COMMENT ON COLUMN users.role_id        IS 'User role; the administrator changes roles (spec, item 12)';
COMMENT ON COLUMN users.password_hash  IS 'Password hash, never stored in plain text';
COMMENT ON COLUMN users.status         IS 'Status: ACTIVE — active, BLOCKED — blocked (spec, section 5)';

CREATE INDEX idx_users_role ON users (role_id);

-- ---------------------------------------------------------------------
-- Courses (entity "Course" from the spec)
-- ---------------------------------------------------------------------
CREATE TABLE courses (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    author_id   bigint       NOT NULL REFERENCES users (id),
    title       varchar(200) NOT NULL,
    description text         NOT NULL,
    status      varchar(15)  NOT NULL DEFAULT 'DRAFT'
                CHECK (status IN ('DRAFT', 'PUBLISHED')),     -- draft / published
    created_at  timestamptz  NOT NULL DEFAULT now(),
    updated_at  timestamptz  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  courses            IS 'Course (spec, section 5)';
COMMENT ON COLUMN courses.author_id  IS 'Content author who teaches the course (spec, item 8)';
COMMENT ON COLUMN courses.status     IS 'Status: DRAFT — draft, PUBLISHED — published (spec, section 5)';

CREATE INDEX idx_courses_author ON courses (author_id);
CREATE INDEX idx_courses_status ON courses (status);

-- ---------------------------------------------------------------------
-- Materials (entity "Material" from the spec)
-- ---------------------------------------------------------------------
CREATE TABLE materials (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    course_id  bigint       NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    title      varchar(200) NOT NULL,
    type       varchar(10)  NOT NULL
               CHECK (type IN ('TEXT', 'DOCUMENT', 'VIDEO')),  -- text / document / video (spec, item 7)
    label      varchar(50),                                    -- free-form tag: recipe, lecture, checklist, ...
    access     varchar(10)  NOT NULL
               CHECK (access IN ('FREE', 'PAID')),             -- free / paid (spec, item 7)
    content    text         NOT NULL DEFAULT '',               -- material text or a link/file name
    status     varchar(15)  NOT NULL DEFAULT 'DRAFT'
               CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),  -- draft / published / archived
    sort_order integer      NOT NULL DEFAULT 0,                -- position in the course table of contents (spec, item 3)
    created_at timestamptz  NOT NULL DEFAULT now(),
    updated_at timestamptz  NOT NULL DEFAULT now()
);

COMMENT ON TABLE  materials            IS 'Course material (spec, section 5)';
COMMENT ON COLUMN materials.course_id  IS 'Course the material belongs to (deleting a course deletes its materials)';
COMMENT ON COLUMN materials.type       IS 'Type: TEXT — text, DOCUMENT — document, VIDEO — video (spec, item 7)';
COMMENT ON COLUMN materials.label      IS 'Free-form tag shown next to the title: recipe, lecture, checklist, ... (the content itself is TEXT)';
COMMENT ON COLUMN materials.access     IS 'Access: FREE — free, PAID — paid (spec, item 7)';
COMMENT ON COLUMN materials.content    IS 'Content: text, or a link to a file/video';
COMMENT ON COLUMN materials.status     IS 'Status: DRAFT / PUBLISHED / ARCHIVED (spec, section 5)';
COMMENT ON COLUMN materials.sort_order IS 'Position in the course table of contents';

CREATE INDEX idx_materials_course     ON materials (course_id);
CREATE INDEX idx_materials_course_sort ON materials (course_id, sort_order);
CREATE INDEX idx_materials_status     ON materials (status);

-- ---------------------------------------------------------------------
-- Subscriptions (entity "Subscription" from the spec). An access request
-- is a subscription with status REQUESTED (spec, item 4): the administrator
-- approves (dates are set, status -> ACTIVE) or rejects it (status -> CANCELLED).
-- Extension is done by changing the end date (spec, item 9).
-- ---------------------------------------------------------------------
CREATE TABLE subscriptions (
    id           bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id      bigint      NOT NULL REFERENCES users (id),
    course_id    bigint      NOT NULL REFERENCES courses (id),
    date_start   date,                                          -- set when the administrator approves the request
    date_end     date,
    status       varchar(15) NOT NULL DEFAULT 'REQUESTED'
                 CHECK (status IN ('REQUESTED', 'ACTIVE', 'EXPIRED', 'CANCELLED')),
    cancelled_by bigint      REFERENCES users (id),             -- who cancelled: the user or the administrator
    created_at   timestamptz NOT NULL DEFAULT now(),
    updated_at   timestamptz NOT NULL DEFAULT now(),
    -- start date must not be after the end date (when both are set)
    CONSTRAINT chk_subscription_dates
        CHECK (date_start IS NULL OR date_end IS NULL OR date_start <= date_end),
    -- "cancelled by" is set if and only if the subscription is cancelled (spec, section 5)
    CONSTRAINT chk_subscription_cancelled_by
        CHECK ((status = 'CANCELLED') = (cancelled_by IS NOT NULL)),
    -- an active subscription always has both dates
    CONSTRAINT chk_subscription_active_dates
        CHECK (status <> 'ACTIVE' OR (date_start IS NOT NULL AND date_end IS NOT NULL))
);

COMMENT ON TABLE  subscriptions            IS 'Course subscription. Status REQUESTED is an access request (spec, items 4, 9)';
COMMENT ON COLUMN subscriptions.user_id    IS 'User who got access';
COMMENT ON COLUMN subscriptions.course_id  IS 'Course the subscription is for';
COMMENT ON COLUMN subscriptions.date_start IS 'Subscription start date (set by the administrator)';
COMMENT ON COLUMN subscriptions.date_end   IS 'Subscription end date';
COMMENT ON COLUMN subscriptions.status     IS 'Status: REQUESTED — requested, ACTIVE — active, EXPIRED — expired, CANCELLED — cancelled (spec, section 5)';
COMMENT ON COLUMN subscriptions.cancelled_by IS 'Who cancelled: the user (spec, item 5) or the administrator (spec, item 9)';

CREATE INDEX idx_subscriptions_user   ON subscriptions (user_id);
CREATE INDEX idx_subscriptions_course ON subscriptions (course_id);
CREATE INDEX idx_subscriptions_status ON subscriptions (status);

-- a user has at most one pending subscription to the same course
CREATE UNIQUE INDEX ux_subscriptions_pending
    ON subscriptions (user_id, course_id)
    WHERE status IN ('REQUESTED', 'ACTIVE');

-- ---------------------------------------------------------------------
-- Subscription status change history (NFR: reliability — "subscription
-- status history is kept"; section 5 — auditability)
-- ---------------------------------------------------------------------
CREATE TABLE subscription_history (
    id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subscription_id bigint      NOT NULL REFERENCES subscriptions (id) ON DELETE CASCADE,
    old_status      varchar(15),                                 -- NULL for the first event
    new_status      varchar(15) NOT NULL,
    changed_by      bigint      NOT NULL REFERENCES users (id),  -- who performed the change
    changed_at      timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE  subscription_history IS 'Subscription status change history (who, when, what changed)';
COMMENT ON COLUMN subscription_history.old_status IS 'Previous status (NULL for the first event)';
COMMENT ON COLUMN subscription_history.new_status IS 'New status';
COMMENT ON COLUMN subscription_history.changed_by IS 'User who made the change (administrator or the user themselves)';

CREATE INDEX idx_sub_history_subscription ON subscription_history (subscription_id);
CREATE INDEX idx_sub_history_changed_at   ON subscription_history (changed_at DESC);

-- ---------------------------------------------------------------------
-- Course reviews and ratings (secondary feature, spec, item 14)
-- ---------------------------------------------------------------------
CREATE TABLE reviews (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    course_id  bigint  NOT NULL REFERENCES courses (id) ON DELETE CASCADE,
    rating     integer NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    text    NOT NULL DEFAULT '',
    created_at timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE  reviews            IS 'Course review and rating (spec, item 14)';
COMMENT ON COLUMN reviews.user_id    IS 'User who left the review';
COMMENT ON COLUMN reviews.course_id  IS 'Course the review is for';
COMMENT ON COLUMN reviews.rating     IS 'Rating from 1 to 5';
COMMENT ON COLUMN reviews.comment    IS 'Review text';

CREATE INDEX idx_reviews_course ON reviews (course_id);
CREATE INDEX idx_reviews_user   ON reviews (user_id);

-- ---------------------------------------------------------------------
-- Event journal (entity "Event journal" from the spec, spec, item 12)
-- Log of subscription grants/cancellations and access facts.
-- ---------------------------------------------------------------------
CREATE TABLE event_log (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id    bigint      REFERENCES users (id) ON DELETE SET NULL,  -- NULL for system events
    event_type varchar(30) NOT NULL
               CHECK (event_type IN (
                   'SUBSCRIPTION_REQUESTED',   -- access request submitted
                   'SUBSCRIPTION_APPROVED',    -- request approved, subscription granted
                   'SUBSCRIPTION_REJECTED',    -- request rejected
                   'SUBSCRIPTION_EXTENDED',    -- subscription extended
                   'SUBSCRIPTION_CANCELLED',   -- subscription cancelled (by user or administrator)
                   'ACCESS_GRANTED',           -- access to a paid material granted
                   'ACCESS_DENIED',            -- access attempt without an active subscription
                   'USER_BLOCKED', 'USER_UNBLOCKED',
                   'ROLE_CHANGED',             -- user role changed (spec, item 12)
                   'COURSE_CREATED', 'COURSE_UPDATED', 'COURSE_PUBLISHED', 'COURSE_DELETED',
                   'MATERIAL_CREATED', 'MATERIAL_UPDATED', 'MATERIAL_PUBLISHED', 'MATERIAL_ARCHIVED',
                   'REVIEW_ADDED'
               )),
    details    text,
    event_date timestamptz NOT NULL DEFAULT now()
);

COMMENT ON TABLE  event_log            IS 'Event journal: log of subscription grants/cancellations and access facts (spec, item 12)';
COMMENT ON COLUMN event_log.event_type IS 'Event type';
COMMENT ON COLUMN event_log.details    IS 'Event details (e.g. material id on an access fact)';

CREATE INDEX idx_event_log_user ON event_log (user_id);
CREATE INDEX idx_event_log_date ON event_log (event_date DESC);