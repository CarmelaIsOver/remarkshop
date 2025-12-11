package com.remarkshop.service;

import com.remarkshop.dto.Result;
import com.remarkshop.entity.ShopType;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务�?
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IShopTypeService extends IService<ShopType> {
    Result queryTypeList();
}

