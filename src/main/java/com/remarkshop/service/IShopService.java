package com.remarkshop.service;

import com.remarkshop.dto.Result;
import com.remarkshop.entity.Shop;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务�?
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopService extends IService<Shop> {

    Result queryById(Long id);
    Result update(Shop shop);
    Result queryShopByType(Integer typeId, Integer current, Double x, Double y);
}

