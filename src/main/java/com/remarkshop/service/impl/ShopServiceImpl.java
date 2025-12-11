package com.remarkshop.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.remarkshop.dto.Result;
import com.remarkshop.entity.Shop;
import com.remarkshop.mapper.ShopMapper;
import com.remarkshop.service.IShopService;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.remarkshop.utils.CacheClient;
import com.remarkshop.utils.RedisConstants;
import com.remarkshop.utils.RedisData;
import com.remarkshop.utils.SystemConstants;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.geo.Distance;
import org.springframework.data.geo.GeoResult;
import org.springframework.data.geo.GeoResults;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.domain.geo.GeoReference;
import org.springframework.stereotype.Service;


import javax.annotation.Resource;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.remarkshop.utils.RedisConstants.*;
import static com.remarkshop.utils.RedisConstants.LOCK_SHOP_KEY;

@Service
public class ShopServiceImpl extends ServiceImpl<ShopMapper, Shop> implements IShopService {
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CacheClient cacheClient;

    @Override
    public Result queryById(Long id){
        //缓存穿�?
        Shop shop = queryWithPassThrough( id);

        //互斥锁解决缓存击�?
        //Shop shop = queryWithMutex(id);

        //逻辑过期解决缓存击穿
        //Shop shop = queryWithLogicalExpire(id);
        if(shop==null)
            return Result.fail("店铺不存�?);
        return Result.ok(shop);
    }

    public Shop queryWithMutex(Long id) {
        //1.从redis查缓�?
        String shopJson = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
        //2.判断是否存在
        if (StrUtil.isNotBlank(shopJson)) {
            //3.存在，直接返�?
            Shop shop = JSONUtil.toBean(shopJson, Shop.class);
            return shop;
        }
        //判断命中的是否为空�?
        if (shopJson != null)
            return null;
        //实现缓存重构
        //4.1获取互斥�?
        String lockKey = LOCK_SHOP_KEY + id;
        Shop shop = null;
        try {
            //4.2判断是否获取成功
            boolean isLock = tryLock(lockKey);
            if (!isLock) {
                //4.3失效，则休眠重试
                Thread.sleep(50);
            }
            //4.4成功，根据id查询数据�?
            shop = getById(id);
            //5.不存在，返回错误
            if (shop == null) {
                stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
                return null;
            }
            //6.写入redis
            stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        } finally {
            //7.释放互斥�?
            unLock(lockKey);
        }
        return shop;
    }

   public Shop queryWithPassThrough(Long id) {
       //1.从redis查缓�?
       String shopJson = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
       //2.判断是否存在
       if (StrUtil.isNotBlank(shopJson)) {
           //3.存在，直接返�?
           Shop shop = JSONUtil.toBean(shopJson, Shop.class);
           return shop;
       }
       if (shopJson != null)
           return null;
       //4.不存在，根据id查询数据�?
       Shop shop = getById(id);
       //5.不存在，返回错误
       if (shop == null) {
           stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_NULL_TTL, TimeUnit.MINUTES);
           return null;
       }
       //6.存在，写入redis，返�?
       stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(shop), RedisConstants.CACHE_SHOP_TTL, TimeUnit.MINUTES);
       return shop;
   }

   private static final ExecutorService CACEH_REBUILD_EXECUTOR = Executors.newFixedThreadPool(10);
   public Shop queryWithLogicalExpire(Long id){
       //1.从redis查缓�?
       String shopJson = stringRedisTemplate.opsForValue().get(CACHE_SHOP_KEY + id);
       //2.判断是否存在
       if (StrUtil.isBlank(shopJson)) {
           //3.存在，直接返�?
          return null;
       }
       //4.命中，需要先把json反序列化为对�?
       RedisData redisData = JSONUtil.toBean(shopJson, RedisData.class);
       JSONObject data = (JSONObject) redisData.getData();
       Shop shop = JSONUtil.toBean(data, Shop.class);
       LocalDateTime expireTime = redisData.getExpireTime();
       //5.判断是否过期
       if (expireTime.isAfter(LocalDateTime.now()))
       //5.1.未过期，直接返回店铺信息
           return shop;

       //5.2.过期，需要缓存重�?
       //6.缓存重建
       //6.1获取互斥�?
       String lockKey = LOCK_SHOP_KEY + id;
       //6.2是否获取成功
       boolean isLock = tryLock(lockKey);
       if (isLock) {
       //6.3成功，开启独立线程，实现缓存重建
           CACEH_REBUILD_EXECUTOR.submit(() -> {
               try {
                   //重建缓存
                   this.saveShop(id, 20L);
               } catch (Exception e) {
                   throw new RuntimeException(e);
               }finally {
                   //释放�?
                   unLock(lockKey);
               }

           });
       }
       //6.4返回过期的店铺信�?
       return shop;
   }

   private boolean tryLock(String key) {
       Boolean flag = stringRedisTemplate.opsForValue().setIfAbsent(key, "1",10, TimeUnit.SECONDS);
       return flag != null && flag;
   }

   private void unLock(String key) {
       stringRedisTemplate.delete(key);
   }

    @Override
    public Result update(Shop shop) {
        Long id = shop.getId();
        if(id==null)
            return Result.fail("店铺id不能为空");
        updateById(shop);
        stringRedisTemplate.delete(CACHE_SHOP_KEY+id);
        return Result.ok();
    }



    public Result saveShop(Long id, Long expireSeconds) {
        //1.获取店铺数据
        Shop shop = getById(id);
        //2.封装逻辑过期时间
        RedisData redisData = new RedisData();
        redisData.setData(shop);
        redisData.setExpireTime(LocalDateTime.now().plusSeconds(expireSeconds));
        //3.写入redis
        stringRedisTemplate.opsForValue().set(CACHE_SHOP_KEY + id, JSONUtil.toJsonStr(redisData));
        return Result.ok();
    }

    @Override
    public Result queryShopByType(Integer typeId, Integer current, Double x, Double y) {
        //1 判断是否需要根据坐标查�?
        if(x==null||y==null){
            Page<Shop> page = query()
                    .eq("type_id", typeId)
                    .page(new Page<>(current, SystemConstants.DEFAULT_PAGE_SIZE));
            return Result.ok(page.getRecords());
        }
        //2 计算分页参数
        int from = (current-1)*SystemConstants.DEFAULT_PAGE_SIZE;
        int end= current*SystemConstants.DEFAULT_PAGE_SIZE;
        //3 查询redis，按照距离排序，分页
        String key= "shop:geo:"+typeId;
        GeoResults<RedisGeoCommands.GeoLocation<String>> results=stringRedisTemplate.opsForGeo()
                .search(key,
                        GeoReference.fromCoordinate(x,y),
                        new Distance(5000),
                        RedisGeoCommands.GeoSearchCommandArgs.newGeoSearchArgs().includeDistance().limit(end));

        //4 解析出id
        if(results==null){
            return Result.ok(Collections.emptyList());
        }
        List<GeoResult<RedisGeoCommands.GeoLocation<String>>> list = results.getContent();
            //4.1 截取from-end的部�?
            List<Long>ids=new ArrayList<>(list.size());
            Map<String,Distance> distanceMap=new HashMap<>(list.size());
            list.stream().skip(from).forEach(geoResult -> {
            //4.2 获取店铺id
            String shopIdStr=geoResult.getContent().getName();
            //4.3 获取距离
            Distance distance=geoResult.getDistance();
        });
        //5 根据id查询shop
        String idStr=StrUtil.join(",",ids);
        List<Shop> shops = query().in("id", ids).last("order by field(id," + idStr + ")").list();
        for(Shop shop:shops){
            shop.setDistance(distanceMap.get(shop.getId().toString()).getValue());
        }
        //返回
        return Result.ok(shops);
   }
}

