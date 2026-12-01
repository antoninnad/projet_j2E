CREATE TABLE IF NOT EXISTS node_contributor_permissions (
    node_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    permission VARCHAR(16) NOT NULL,
    PRIMARY KEY (node_id, user_id),
    CONSTRAINT fk_contributor_permission_node FOREIGN KEY (node_id) REFERENCES nodes(id) ON DELETE CASCADE,
    CONSTRAINT fk_contributor_permission_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

INSERT INTO node_contributor_permissions (node_id, user_id, permission)
SELECT nc.node_id, nc.user_id, 'EDIT'
FROM node_contributors nc
WHERE NOT EXISTS (
    SELECT 1
    FROM node_contributor_permissions existing
    WHERE existing.node_id = nc.node_id
      AND existing.user_id = nc.user_id
);
