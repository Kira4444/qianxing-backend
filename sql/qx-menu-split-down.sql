SET NAMES utf8mb4;
START TRANSACTION;
CREATE TEMPORARY TABLE qx_expected LIKE sys_menu;
INSERT INTO qx_expected VALUES
(7981,'运营概览',7980,1,'overview','qx/index','','QxOverview',1,1,'C','0','0','qx:manage','chart','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7982,'测评与定价',7980,2,'templates','qx/index','','QxTemplates',1,1,'C','0','0','qx:manage','edit','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7983,'题库',7980,3,'questions','qx/index','','QxQuestions',1,1,'C','0','0','qx:manage','form','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7984,'报告模板',7980,4,'reports','qx/index','','QxReports',1,1,'C','0','0','qx:manage','documentation','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7985,'外观设计',7980,5,'appearance','qx/index','','QxAppearance',1,1,'C','0','0','qx:manage','theme','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7986,'领取链接管理',7980,6,'links','qx/index','','QxLinks',1,1,'C','0','0','qx:manage','link','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7987,'订单与报告记录',7980,7,'orders','qx/index','','QxOrders',1,1,'C','0','0','qx:manage','money','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7988,'运营设置',7980,8,'preferences','qx/index','','QxPreferences',1,1,'C','0','0','qx:manage','guide','admin',sysdate(),'',NULL,'千星运营子菜单v1');
SELECT COUNT(*) INTO @matched FROM sys_menu m JOIN qx_expected e ON m.menu_id <=> e.menu_id AND m.menu_name <=> e.menu_name AND m.parent_id <=> e.parent_id AND m.order_num <=> e.order_num AND m.path <=> e.path AND m.component <=> e.component AND m.query <=> e.query AND m.route_name <=> e.route_name AND m.is_frame <=> e.is_frame AND m.is_cache <=> e.is_cache AND m.menu_type <=> e.menu_type AND m.visible <=> e.visible AND m.status <=> e.status AND m.perms <=> e.perms AND m.icon <=> e.icon AND m.create_by <=> e.create_by AND m.update_by <=> e.update_by AND m.update_time <=> e.update_time AND m.remark <=> e.remark;
UPDATE sys_menu SET component='qx/index',menu_type='C' WHERE menu_id=7980 AND parent_id=0 AND path='qianxing' AND menu_name='千星运营' AND perms='qx:manage' AND remark='千星研究所' AND component='' AND menu_type='M' AND @matched=8
 AND NOT EXISTS(SELECT 1 FROM sys_role_menu WHERE menu_id BETWEEN 7980 AND 7988)
 AND (SELECT COUNT(*) FROM (SELECT menu_id FROM sys_menu WHERE parent_id=7980 OR parent_id BETWEEN 7981 AND 7988 LIMIT 9) q)=8;
SET @changed=ROW_COUNT();
DELETE m FROM sys_menu m JOIN qx_expected e ON m.menu_id <=> e.menu_id AND m.menu_name <=> e.menu_name AND m.parent_id <=> e.parent_id AND m.order_num <=> e.order_num AND m.path <=> e.path AND m.component <=> e.component AND m.query <=> e.query AND m.route_name <=> e.route_name AND m.is_frame <=> e.is_frame AND m.is_cache <=> e.is_cache AND m.menu_type <=> e.menu_type AND m.visible <=> e.visible AND m.status <=> e.status AND m.perms <=> e.perms AND m.icon <=> e.icon AND m.create_by <=> e.create_by AND m.update_by <=> e.update_by AND m.update_time <=> e.update_time AND m.remark <=> e.remark WHERE @changed=1;
DROP TEMPORARY TABLE qx_expected;
COMMIT;
