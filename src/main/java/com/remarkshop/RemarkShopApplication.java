package com.remarkshop;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.remarkshop.mapper")
@SpringBootApplication
public class RemarkShopApplication {

    public static void main(String[] args) {
        SpringApplication.run(RemarkShopApplication.class, args);
    }

}
