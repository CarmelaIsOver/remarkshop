package com.remarkshop.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.bean.copier.CopyOptions;
import cn.hutool.core.lang.UUID;
import cn.hutool.core.util.RandomUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.remarkshop.dto.LoginFormDTO;
import com.remarkshop.dto.Result;
import com.remarkshop.dto.UserDTO;
import com.remarkshop.entity.User;
import com.remarkshop.mapper.UserMapper;
import com.remarkshop.service.IUserService;
import com.remarkshop.utils.RegexUtils;
import com.remarkshop.utils.UserHolder;
import lombok.extern.slf4j.Slf4j;
import net.sf.jsqlparser.statement.select.KSQLJoinWindow;
import net.sf.jsqlparser.statement.select.KSQLWindow;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.connection.BitFieldSubCommands;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static com.remarkshop.utils.RedisConstants.*;

/**
 * <p>
 * 服务实现�?
 * </p>
 *
 * @author 虎哥
 * @since 2021-12-22
 */
@Slf4j
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements IUserService {

    private final StringRedisTemplate stringRedisTemplate;
    private final RedisTemplate redisTemplate;

    public UserServiceImpl(StringRedisTemplate stringRedisTemplate, @Qualifier("redisTemplate") RedisTemplate redisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Result sendCode(String phone , HttpSession session) {
        //1.校验手机�?
        if(RegexUtils.isPhoneInvalid(phone)) {
            //2.如果不符合返回错误信�?
            return Result.fail("手机号格式错�?);
        }
        //3.符合，生成验证码
        String code = RandomUtil.randomNumbers(6);
        //4.保存验证码到redis
        stringRedisTemplate.opsForValue().set(LOGIN_CODE_KEY+phone,code,LOGIN_CODE_TTL, TimeUnit.MINUTES);
        //5.发送验证码
        log.debug("发送验证码成功，验证码：{}",code);

        return Result.ok();
    }

    @Override
    public Result login(LoginFormDTO loginform, HttpSession session) {
        //1.校验手机号�?
        String phone = loginform.getPhone();
        if(RegexUtils.isPhoneInvalid(phone))
            return Result.fail("手机号格式错�?);
        //2.校验验证�?
        Object cachecode=stringRedisTemplate.opsForValue().get(LOGIN_CODE_KEY+phone);
        String code = loginform.getCode();
        if(cachecode==null||!cachecode.equals(code)){
        //3.不一致报�?
            return Result.fail("验证码错�?);
        }
        //4.一致，根据手机号查询用�?
        User user=query().eq("phone",phone).one();
        //5.判断用户是否存在
        if(user==null)
            //6.不存�?
            user = createUSerWithPhone(phone);

        //7.保存用户到redis
        //7.1生成token,作为登录令牌
        String token=UUID.randomUUID().toString(true);
        //7.2将user对象装维hash储存
        UserDTO userDTO = BeanUtil.copyProperties(user, UserDTO.class);
        Map<String,Object> userMap = BeanUtil.beanToMap(userDTO,new HashMap<>(),
                CopyOptions.create()
                        .setIgnoreNullValue(true)
                        .setFieldValueEditor((fieldName,fieldValue)->fieldValue.toString()));
        //7.3存储
        String tokenKey = LOGIN_USER_KEY+token;
        stringRedisTemplate.opsForHash().putAll(tokenKey, userMap);
        //7.4设置token有效�?
        stringRedisTemplate.expire(tokenKey,LOGIN_USER_TTL,TimeUnit.MINUTES);
        //8.返回token
        return Result.ok(token);
    }

    private User createUSerWithPhone(String phone) {
        User user=new User();
        user.setPhone(phone);
        user.setNickName("user_"+RandomUtil.randomString(10));
        save(user);
        return user;
    }

    @Override
    public Result sign(){
        //1 获取当前用户
        Long userId= UserHolder.getUser().getId();
        //2 获取日期
        LocalDateTime now = LocalDateTime.now();
        //3 拼接key
        String keySuffix=now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key="sign"+userId+keySuffix;
        //4 获取今天是本月第几天
        int dayOfMonth=now.getDayOfMonth();
        //5 写入Redis setbit key offset 1
        stringRedisTemplate.opsForValue().setBit(key,dayOfMonth-1,true);
        return Result.ok();
    }

    @Override
    public Result signCount(){
        //1 获取当前用户
        Long userId= UserHolder.getUser().getId();
        //2 获取日期
        LocalDateTime now=LocalDateTime.now();
        //3 拼接key
        String keySuffix=now.format(DateTimeFormatter.ofPattern(":yyyyMM"));
        String key="sign"+userId+keySuffix;
        //4 获取今天是本月第几天
        int dayOfMonth=now.getDayOfMonth();
            //5 获取本月截至今天为止所有的签到记录
            List<Long> result=stringRedisTemplate.opsForValue().bitField(key,
                    BitFieldSubCommands.create()
                            .get(BitFieldSubCommands.BitFieldType.unsigned(dayOfMonth)).valueAt(0));
            if(result==null||result.isEmpty()){
                return Result.ok(0);
            }
            Long num=result.get(0);
            if(num==null||num==0){
                return Result.ok(0);
        }
        //6 循环遍历
        int count=0;
        while(true){
            if((num&1)==0){
                break;
            }else{
                count++;
            }
            num>>>=1;
        }
        return Result.ok(count);
    }















































}

