package wonit.chainone.backend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.service.OrderQueryService;
import wonit.chainone.backend.domain.company.service.CreditInfoService;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;

@SpringBootTest(properties = {
        "app.datasource.rds.url=jdbc:h2:mem:rds-context;MODE=MySQL",
        "app.datasource.rds.username=sa",
        "app.datasource.rds.password=",
        "app.datasource.rds.driver-class-name=org.h2.Driver",
        "app.datasource.trade.url=jdbc:h2:mem:trade-context;MODE=MySQL",
        "app.datasource.trade.username=sa",
        "app.datasource.trade.password=",
        "app.datasource.trade.driver-class-name=org.h2.Driver",
        "auth.jwt.secret=a-32-byte-or-longer-test-secret-value"
})
class BackendApplicationTests {
	@Autowired CompanyRepository companies;
	@Autowired CreditInfoRepository creditInfos;
	@Autowired OrderRepository orders;
	@Autowired OrderQueryService orderQueryService;
	@Autowired CreditInfoService creditInfoService;
	@Autowired @Qualifier("rdsDataSource") DataSource rdsDataSource;
	@Autowired @Qualifier("tradeDataSource") DataSource tradeDataSource;

	@Test
	void contextLoads() {
	}

	@Test
	void tradeRecordsAndCompaniesUseDifferentDatabases() throws Exception {
		Company buyer = companies.save(Company.builder().businessNumber("1111111111").loginId("buyer")
				.password("test").companyName("Buyer").status(CompanyStatus.APPROVED).build());
		Company supplier = companies.save(Company.builder().businessNumber("2222222222").loginId("supplier")
				.password("test").companyName("Supplier").status(CompanyStatus.APPROVED).build());
		CreditInfo creditInfo = creditInfos.save(CreditInfo.builder().company(supplier).build());
		Order order = orders.save(Order.builder().orderNumber("PO-DUAL-TEST").buyer(buyer).supplier(supplier)
				.itemName("Part").orderAmount(BigDecimal.TEN).orderStatus("PENDING").build());

		assertEquals(supplier.getId(), creditInfos.findById(creditInfo.getId()).orElseThrow().getCompanyId());
		assertEquals(buyer.getId(), orders.findById(order.getId()).orElseThrow().getBuyerId());
		assertEquals("Supplier", orderQueryService.findOrders(buyer.getId(), "sent", false, 0, 10)
				.getFirst().counterpartyName());
		assertEquals("Supplier", creditInfoService.getCreditInfos(null, null, null).getFirst().companyName());
		try (var rds = rdsDataSource.getConnection(); var trade = tradeDataSource.getConnection()) {
			assertTrue(rds.getMetaData().getTables(null, null, "COMPANY", null).next());
			assertFalse(rds.getMetaData().getTables(null, null, "ORDERS", null).next());
			assertTrue(trade.getMetaData().getTables(null, null, "ORDERS", null).next());
			assertFalse(trade.getMetaData().getTables(null, null, "COMPANY", null).next());
		}
	}

}
