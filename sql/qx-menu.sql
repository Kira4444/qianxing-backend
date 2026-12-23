SET NAMES utf8mb4;
INSERT INTO sys_menu VALUES (7980,'千星运营',0,0,'qianxing','','','',1,0,'M','0','0','qx:manage','dashboard','admin',sysdate(),'',NULL,'千星研究所');
INSERT INTO sys_menu VALUES
(7981,'运营概览',7980,1,'overview','qx/index','','QxOverview',1,1,'C','0','0','qx:manage','chart','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7982,'测评与定价',7980,2,'templates','qx/index','','QxTemplates',1,1,'C','0','0','qx:manage','edit','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7983,'题库',7980,3,'questions','qx/index','','QxQuestions',1,1,'C','0','0','qx:manage','form','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7984,'报告模板',7980,4,'reports','qx/index','','QxReports',1,1,'C','0','0','qx:manage','documentation','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7985,'外观设计',7980,5,'appearance','qx/index','','QxAppearance',1,1,'C','0','0','qx:manage','theme','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7986,'领取链接管理',7980,6,'links','qx/index','','QxLinks',1,1,'C','0','0','qx:manage','link','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7987,'订单与报告记录',7980,7,'orders','qx/index','','QxOrders',1,1,'C','0','0','qx:manage','money','admin',sysdate(),'',NULL,'千星运营子菜单v1'),
(7988,'运营设置',7980,8,'preferences','qx/index','','QxPreferences',1,1,'C','0','0','qx:manage','guide','admin',sysdate(),'',NULL,'千星运营子菜单v1');
