-- Optional MySQL 9.7 migration for existing SilverPilot demo volumes only.
-- Use a NEW connection to a verified, backed-up copy first. See database/README.md.
-- Default: preview counts. For a reviewed application, run in a separate maintenance
-- session with SET @silverpilot_date_changes = 'apply-20261226'; immediately before SOURCE.
-- Never use --force. Do not run while the application writes to the database.
-- Fingerprints use only the public synthetic fixture at eb9d48b. They are NOT
-- calculated from passwords, account secrets, or any deployed database.
SET @sp_do_dates = (CAST(@silverpilot_date_changes AS BINARY) <=> 'apply-20261226');
SET @silverpilot_date_changes = NULL;

CREATE TEMPORARY TABLE sp_demo_birthdays_20261226 (
    uid INT PRIMARY KEY, restored DATE NOT NULL, digest CHAR(64) CHARACTER SET ascii NOT NULL
);
INSERT INTO sp_demo_birthdays_20261226 VALUES
    (1, '1985-01-01', '18e3cd84712308b694eadbe805168b882f480df3ef3733437d0306dc2ea059e4'),
    (2, '1993-03-03', '1d2e482a635eb73a115428572dcb63bac1ef71a9a29b127fe306f0714843fe26'),
    (3, '1990-02-02', '5c15d53f1416ee6044d4d29b27647fe32e45f14ac2fefa8dc0eba49b7f59a3e3'),
    (4, '1952-03-03', '886e707819633bd98baa234d2448c157dc2f4d9a4dfb2e1d4ff7ffcdd944ffed'),
    (5, '1984-07-12', '3065237a36d977d890e440c94223a4d4763f48425692ccac818280f5f6bdb601'),
    (6, '1989-06-30', '0358ce4de0c4941700d974019458a52998c9870645938f243936d8575e803422'),
    (7, '1978-11-17', '7667c45299b4c0f5be4adfe456aa8670f57bb4e3e50db0f143d7f0ec3ec17632'),
    (8, '1951-10-10', '5757ad19d40cbfe2beac2ad8a4db8182735def27a01ce598d95c3069e621c543'),
    (9, '1963-03-09', 'f3035842391d9360e21f11aecf3060544b1bf3304e095194d6abfc765ee45d42'),
    (10, '1958-12-27', '14edae2ea35f3867dc7d64bd0e82848b4dbcf883128ec7dbc6aa70bddee51ed3'),
    (11, '1965-11-12', '07d45a800cd1c92fee68b5e451837e2912432141be3693624c3368b7e230a7d7'),
    (12, '1960-05-20', '830c164a4558426d0420e98f309893ba42a4020b9d90396f265bf96fbbaa7d35'),
    (13, '1955-08-15', 'e3e2b7a0951330ab7b3a250d9fa3b6c99c22caa4dc19f9c371cc3718c1ca4843'),
    (14, '1949-10-01', '6fb6df37ff3ebeb53fbec46639584c3811238fbf4ef64d005df59d7595ae029b'),
    (15, '1980-12-12', '25aa6864d4ad866a41c50c78b77b5216d7b2c967df33fe0ac48151e784c45d50'),
    (16, '1995-05-05', '16339c11ea58ed7d412d01dd6a2589a7aeeb5fc8850e99e8ab87b2359afd42a7'),
    (17, '2000-09-23', 'bdac48c810af8ff1158f1d2d00ead3c200faab7aca2dc221c19c88eb3cc95d3f'),
    (18, '1992-11-11', 'e93a861e388d00293f5c08dfbdb5d837437869ff6e47fdc67161f7800a90575b');

CREATE TEMPORARY TABLE sp_demo_reports_20261226 (
    rid INT PRIMARY KEY, restored DATETIME NOT NULL, digest CHAR(64) CHARACTER SET ascii NOT NULL
);
INSERT INTO sp_demo_reports_20261226 VALUES
    (1, '2023-11-17 12:55:27', 'df565dab0ba1e76feb7856bbbef786014d384189fdb807d22e62dc8cc70c5596'),
    (2, '2024-05-20 12:57:25', 'ee772aa8305d11b535e2e86e88bf6a95db2a83853e21502d139e7cba9120c9a9'),
    (3, '2024-05-20 10:13:44', '5da5dfafb999a74fe23daab0804f35345a2bb469a1fcbb5d63bdcd07d83c70af'),
    (4, '2024-05-31 11:02:57', 'e5140c2bc71a0e6b1d157994f0bdde3fdfb081d6fd240641103a62ad7917e00a'),
    (5, '2024-06-01 09:33:14', 'f162267558d5ae821c7961674206a7d4923c5a5d4f18c665ab6d079f20f0b84d'),
    (6, '2024-09-19 18:42:48', '43c60c1b7ac8fafa7756bd5f66bcc2ff9f24f48a0ea021df0d3c72486fb5406f'),
    (7, '2024-10-10 10:00:00', '383b99ae20cd08e282ee56c140f540a9a4dc51e7acd885634a45495918e66f9c'),
    (8, '2025-01-15 14:30:00', 'b7262ce9014ab81ba22823a79578276c8752ca57793478d315b2f7fb21a0a7f2');

-- The legacy user_after_update trigger rewrites comment display names, even
-- when only age changes. Preserve those exact fields, including existing aliases.
CREATE TEMPORARY TABLE sp_demo_comment_display_20261226 AS
SELECT id,user_name,user_telephone,reply_to_name,update_time FROM `comment` WHERE FALSE;

START TRANSACTION;
DELETE s FROM sp_demo_birthdays_20261226 s
LEFT JOIN `user` u ON u.id = s.uid
WHERE u.id IS NULL OR NOT (SHA2(JSON_ARRAY(
    u.id,u.roleId,u.username,u.name,u.sex,u.birthday,u.age,u.idNum,u.telephone,u.address,u.department
),256) <=> s.digest);

DELETE s FROM sp_demo_reports_20261226 s
LEFT JOIN report r ON r.id = s.rid
WHERE r.id IS NULL OR NOT (SHA2(JSON_ARRAY(
    r.id,r.uId,r.dId,r.time,r.height,r.weight,r.bp,r.WBC,r.RBC,r.PLT,r.HGB,r.LYM,r.NEUT,
    r.TCHO,r.TG,r.HDLC,r.LDLC,r.ALT,r.AST,r.SB,r.BS,r.GLU,r.BIL,r.KET,r.URO,r.PH,r.SG,
    r.UA,r.Scr,r.BUN,r.AFP,r.CEA,r.ferritin
),256) <=> s.digest);

SELECT IF(@sp_do_dates,'apply','preview') AS mode,
       (SELECT COUNT(*) FROM sp_demo_birthdays_20261226) AS matching_profiles,
       (SELECT COUNT(*) FROM sp_demo_reports_20261226) AS matching_reports;

-- The join may capture a row twice if both users match. The two copies
-- contain the same values and MySQL updates each matching comment only once.
INSERT INTO sp_demo_comment_display_20261226
SELECT c.id,c.user_name,c.user_telephone,c.reply_to_name,c.update_time
FROM `comment` c JOIN sp_demo_birthdays_20261226 s ON s.uid IN (c.user_id, c.reply_to)
WHERE @sp_do_dates FOR UPDATE;

UPDATE `user` u JOIN sp_demo_birthdays_20261226 s ON s.uid = u.id
SET u.birthday = s.restored, u.age = TIMESTAMPDIFF(YEAR,s.restored,CURRENT_DATE)
WHERE @sp_do_dates AND u.id = s.uid AND YEAR(u.birthday) = 2027
  AND SHA2(JSON_ARRAY(
      u.id,u.roleId,u.username,u.name,u.sex,u.birthday,u.age,u.idNum,u.telephone,u.address,u.department
  ),256) = s.digest;
SET @sp_profiles_changed = ROW_COUNT();

UPDATE `comment` c JOIN sp_demo_comment_display_20261226 d ON d.id = c.id
SET c.user_name = d.user_name, c.user_telephone = d.user_telephone,
    c.reply_to_name = d.reply_to_name, c.update_time = d.update_time
WHERE @sp_do_dates AND (
    NOT (CAST(c.user_name AS BINARY) <=> CAST(d.user_name AS BINARY))
 OR NOT (CAST(c.user_telephone AS BINARY) <=> CAST(d.user_telephone AS BINARY))
 OR NOT (CAST(c.reply_to_name AS BINARY) <=> CAST(d.reply_to_name AS BINARY))
 OR NOT (c.update_time <=> d.update_time));

UPDATE report r JOIN sp_demo_reports_20261226 s ON s.rid = r.id
SET r.time = s.restored
WHERE @sp_do_dates AND r.id = s.rid AND YEAR(r.time) = 2027
  AND SHA2(JSON_ARRAY(
      r.id,r.uId,r.dId,r.time,r.height,r.weight,r.bp,r.WBC,r.RBC,r.PLT,r.HGB,r.LYM,r.NEUT,
      r.TCHO,r.TG,r.HDLC,r.LDLC,r.ALT,r.AST,r.SB,r.BS,r.GLU,r.BIL,r.KET,r.URO,r.PH,r.SG,
      r.UA,r.Scr,r.BUN,r.AFP,r.CEA,r.ferritin
  ),256) = s.digest;
SET @sp_reports_changed = ROW_COUNT();
COMMIT;
SELECT @sp_profiles_changed AS changed_profiles, @sp_reports_changed AS changed_reports;
DROP TEMPORARY TABLE sp_demo_birthdays_20261226, sp_demo_reports_20261226, sp_demo_comment_display_20261226;
SET @sp_do_dates = NULL, @sp_profiles_changed = NULL, @sp_reports_changed = NULL;
