package com.xinqing.ai.auth.mapper;

import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {
  @Select(
    "SELECT id, username, email, nickname, phone, password_hash AS passwordHash, role, user_type AS userType FROM sys_user WHERE username = #{username} LIMIT 1"
  )
  UserRecord findByUsername(String username);

  @Select(
    "SELECT id, username, email, nickname, phone, password_hash AS passwordHash, role, user_type AS userType FROM sys_user WHERE email = #{email} LIMIT 1"
  )
  UserRecord findByEmail(String email);

  @Insert(
    "INSERT INTO sys_user (username, email, nickname, phone, password_hash, role, user_type) VALUES (#{username}, #{email}, #{nickname}, #{phone}, #{passwordHash}, #{role}, #{userType})"
  )
  @Options(useGeneratedKeys = true, keyProperty = "id")
  void insert(UserRecord user);

  class UserRecord {

    private Long id;
    private String username;
    private String email;
    private String nickname;
    private String phone;
    private String passwordHash;
    private String role;
    private int userType;

    public Long getId() {
      return id;
    }

    public void setId(Long id) {
      this.id = id;
    }

    public String getUsername() {
      return username;
    }

    public void setUsername(String username) {
      this.username = username;
    }

    public String getEmail() {
      return email;
    }

    public void setEmail(String email) {
      this.email = email;
    }

    public String getNickname() {
      return nickname;
    }

    public void setNickname(String nickname) {
      this.nickname = nickname;
    }

    public String getPhone() {
      return phone;
    }

    public void setPhone(String phone) {
      this.phone = phone;
    }

    public String getPasswordHash() {
      return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
      this.passwordHash = passwordHash;
    }

    public String getRole() {
      return role;
    }

    public void setRole(String role) {
      this.role = role;
    }

    public int getUserType() {
      return userType;
    }

    public void setUserType(int userType) {
      this.userType = userType;
    }
  }
}