-- 0 reste reserve a l'administrateur d'entreprise.
-- Les anciens niveaux 0..n sont inverses par departement :
-- ancien le plus eleve devient le nouveau niveau 1, ancien le plus faible devient le nouveau n.
UPDATE memberships AS m
SET access_level = (
    SELECT m2_max.max_level - m.access_level + 1
    FROM (
        SELECT m3.department_id, MAX(m3.access_level) AS max_level
        FROM memberships m3
        GROUP BY m3.department_id
    ) AS m2_max
    WHERE m2_max.department_id = m.department_id
);

-- Meme inversion des seuils dans chaque departement.
UPDATE nodes AS n
SET min_access_level = (
    SELECT n2_max.max_level - n.min_access_level + 1
    FROM (
        SELECT n3.department_id, MAX(n3.min_access_level) AS max_level
        FROM nodes n3
        WHERE n3.department_id IS NOT NULL
        GROUP BY n3.department_id
    ) AS n2_max
    WHERE n2_max.department_id = n.department_id
);
