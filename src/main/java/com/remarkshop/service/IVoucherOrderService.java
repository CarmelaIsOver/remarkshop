package com.remarkshop.service;

import com.remarkshop.dto.Result;
import com.remarkshop.entity.VoucherOrder;
import com.baomidou.mybatisplus.extension.service.IService;

/**
 * <p>
 *  服务�?
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
public interface IVoucherOrderService extends IService<VoucherOrder> {
     Result seckillVoucher(Long voucherId);
     void createVoucherOrder(VoucherOrder voucherorder);
}

