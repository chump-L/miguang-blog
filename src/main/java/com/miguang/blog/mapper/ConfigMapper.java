package com.miguang.blog.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 站点运行时配置（t_config 键值表）数据访问
 */
@Mapper
public interface ConfigMapper {

    String selectByKey(@Param("configKey") String configKey);

    int updateValue(@Param("configKey") String configKey, @Param("configValue") String configValue);

    int insert(@Param("configKey") String configKey, @Param("configValue") String configValue);
}
