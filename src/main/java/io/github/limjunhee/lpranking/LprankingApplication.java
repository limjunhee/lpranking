
package io.github.limjunhee.lpranking;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class LprankingApplication {

	public static void main(String[] args) {
		// 서버(EC2, Docker)의 OS 타임존과 관계없이 LocalDateTime.now()가 한국 시간이 되도록 고정
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
		SpringApplication.run(LprankingApplication.class, args);
	}

}
