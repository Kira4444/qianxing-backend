DELETE FROM sys_menu WHERE menu_id=7980 AND path='qianxing' AND perms='qx:manage' AND component='qx/index' AND menu_name='千星运营' AND remark='千星研究所';
RENAME TABLE qx_orders TO qx_orders_archived, qx_config TO qx_config_archived, qx_visits TO qx_visits_archived;
