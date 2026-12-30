-- 申报附件表:申报阶段就要交申报书/申请表,不能等立项后再传
-- 附件先上传后绑定:上传时 apply_id 为空,保存/提交表单时才绑到申报单
USE `pmhub-workflow`;

CREATE TABLE IF NOT EXISTS `pmhub_apply_file` (
  `id`           varchar(64)  NOT NULL                COMMENT '附件ID',
  `apply_id`     varchar(64)  DEFAULT NULL            COMMENT '所属申报单,上传后未绑定时为NULL',
  `file_name`    varchar(200) NOT NULL                COMMENT '原始文件名,下载时作为保存名',
  `file_size`    bigint       DEFAULT NULL            COMMENT '文件大小(字节)',
  `extension`    varchar(32)  DEFAULT NULL            COMMENT '文件后缀',
  `url`          varchar(300) NOT NULL                COMMENT '相对路径(/profile/apply/...)',
  `path_name`    varchar(300) NOT NULL                COMMENT '服务器绝对路径,读盘下载用',
  `created_by`   varchar(64)  DEFAULT NULL            COMMENT '上传人',
  `created_time` datetime     DEFAULT NULL            COMMENT '上传时间',
  `deleted`      tinyint(1)   NOT NULL DEFAULT 0      COMMENT '逻辑删除,0未删1已删',
  PRIMARY KEY (`id`),
  KEY `idx_apply_file_apply_id` (`apply_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='申报附件';
