package com.xinqing.ai;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@MapperScan({
  "com.xinqing.ai.analysis.mapper",
  "com.xinqing.ai.knowledge.mapper",
  "com.xinqing.ai.chat.mapper",
  "com.xinqing.ai.auth.mapper",
  "com.xinqing.ai.mood.mapper",
  "com.xinqing.ai.alert.mapper",
})
public class PsychologicalAiApplication {

  public static void main(String[] args) {
    SpringApplication.run(PsychologicalAiApplication.class, args);
  }
}
