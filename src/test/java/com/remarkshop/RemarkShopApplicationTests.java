package com.remarkshop;

import com.remarkshop.entity.Shop;
import com.remarkshop.service.impl.ShopServiceImpl;
import com.remarkshop.utils.RedisIdWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.geo.Point;
import org.springframework.data.redis.connection.RedisGeoCommands;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.Resource;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;

@SpringBootTest
class RemarkShopApplicationTests {
    @Resource
    private RedisIdWorker redisIdWorker;

    
    private ExecutorService executor= Executors.newFixedThreadPool(500);
    @Autowired
    private ShopServiceImpl shopService;
    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Test
    void testIdWorker() throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(300);

        Runnable task = () -> {
            for (int i = 0; i < 100; i++) {
                long id = redisIdWorker.nextId("order");
                System.out.println("id = " + id);
            }
            latch.countDown();
        };
        long start = System.currentTimeMillis();
        for (int i = 0; i < 300; i++) {
            executor.submit(task);
        }
        latch.await();
        long end = System.currentTimeMillis();
        System.out.println("耗时�? + (end - start));
    }

    @Test
    void loadShopData() {
        //1 查询店铺信息
        List<Shop> shops=shopService.list();
        //2 把店铺按照typeId分组
        Map<Long,List< Shop>> map=shops.stream().
                collect(Collectors.groupingBy(Shop::getTypeId));
        //3 分批完成写入Redis
        for (Map.Entry<Long, List<Shop>> entry : map.entrySet()) {
            //3.1 获取类型id
            Long typeId = entry.getKey();
            String key="shop:geo:"+typeId;
            //3.2 获取同类型的店铺信息
            List<Shop> value=entry.getValue();
            List< RedisGeoCommands.GeoLocation<String>>locations=new ArrayList<> (value.size());
            //3.3 写入redis GEOADD key 经度 纬度 member
            for(Shop shop:value){
                locations.add(new RedisGeoCommands.GeoLocation<>(
                        shop.getId().toString(),
                        new Point(shop.getX(),shop.getY())
                ));
            }
            stringRedisTemplate.opsForGeo().add(key,locations);
        }
    }

    @Test
    void testHyperLogLog(){
        String[] values=new String[1000];
        int j=0;
        for(int i=0;i<1000000;i++){
            j=i%1000;
            values[j]="user_"+i;
            if(j==999){
                stringRedisTemplate.opsForHyperLogLog().add("hl2",values);

            }
        }
        Long count =stringRedisTemplate.opsForHyperLogLog().size("hl2");
        System.out.println("count = " + count);
    }
}


