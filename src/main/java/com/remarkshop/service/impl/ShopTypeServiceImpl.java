package com.remarkshop.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.remarkshop.dto.Result;
import com.remarkshop.entity.ShopType;
import com.remarkshop.mapper.ShopTypeMapper;
import com.remarkshop.service.IShopTypeService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

/**
 * <p>
 *  服务实现�?
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Service
public class ShopTypeServiceImpl extends ServiceImpl<ShopTypeMapper, ShopType> implements IShopTypeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;
    @Override
    public Result queryTypeList() {
        //1.从redis查缓�?
        String typeListJson = stringRedisTemplate.opsForValue().get("cache:shop:type");
        //2.判断是否存在
        if(StrUtil.isNotBlank(typeListJson)) {
            //3.存在，返�?
            List<ShopType> typeList = JSONUtil.toList(typeListJson, ShopType.class);
            return Result.ok(typeList);
        }
        //4.不存在，查询数据�?
        List<ShopType> typeList = list();
        //5.不存在，返回错误
        if (typeList==null)
            return Result.fail("店铺类型不存�?);
        //6.存在，写入缓�?
        stringRedisTemplate.opsForValue().set("cache:shop:type",JSONUtil.toJsonStr(typeList));
        //7.返回
        return Result.ok(typeList);
    }
}

