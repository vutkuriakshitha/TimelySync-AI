package com.timelysync;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Index creation needs a live MongoDB; turn it off so the context can start without one.
@SpringBootTest(properties = "spring.data.mongodb.auto-index-creation=false")
class TimelysyncBackendApplicationTests {

	@Test
	void contextLoads() {
	}

}
