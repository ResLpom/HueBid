package com.huebid.backend.integrated.sns;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

/** SNS-UC01/02: SQL Server must not receive untyped NULL filter parameters. */
class SnsSearchSqlTest {
    static class CapturingJdbc extends JdbcTemplate {
        String sql;
        Object[] params;
        @Override
        public List<Map<String,Object>> queryForList(String sql, Object... args) {
            this.sql=sql;
            this.params=args;
            return List.of();
        }
        void assertBindings() {
            assertNotNull(sql);
            assertFalse(sql.contains("? IS NULL"));
            assertEquals(sql.chars().filter(c->c=='?').count(),params.length);
        }
    }

    @Test void guestSearchWithEmptyFiltersUsesOnlyPaginationBindings() {
        var db=new CapturingJdbc();
        new SnsService(db).searchAdvanced("",null,null,null,"","",null,null,"NEWEST",0,10);
        db.assertBindings();
        assertEquals(2,db.params.length);
        assertTrue(db.sql.contains("t.CongKhai=1"));
        assertTrue(db.sql.contains("y.TrangThaiYeuCau='APPROVED'"));
        assertEquals(Long.valueOf(0L),db.params[0]);
        assertEquals(Integer.valueOf(10),db.params[1]);
    }

    @Test void allFiltersProduceBoundParametersAndCorrectDates() {
        var db=new CapturingJdbc();
        new SnsService(db).searchAdvanced("  binh %   gom_  ",12L,
                new BigDecimal("100"),new BigDecimal("999"),"Huế","UPCOMING",
                LocalDate.of(2026,11,1),LocalDate.of(2026,11,15),"PRICE_ASC",2,20);
        db.assertBindings();
        assertEquals(10,db.params.length);
        assertEquals("%binh ~% gom~_%",db.params[0]);
        assertEquals("UPCOMING",db.params[5]);
        assertEquals(LocalDate.of(2026,11,1).atStartOfDay().minusHours(7),db.params[6]);
        assertEquals(LocalDate.of(2026,11,16).atStartOfDay().minusHours(7),db.params[7]);
        assertEquals(Long.valueOf(40L),db.params[8]);
        assertEquals(Integer.valueOf(20),db.params[9]);
    }

    @Test void basicSearchAlsoAvoidsNullBindingAndUsesSqlServerLikeEscape() {
        var db=new CapturingJdbc();
        var service=new SnsService(db);
        service.search("",null,0,20);
        db.assertBindings();
        assertEquals(2,db.params.length);
        service.search("abc",3L,0,20);
        db.assertBindings();
        assertTrue(db.sql.contains("ESCAPE '~'"));
        assertEquals(4,db.params.length);
    }

    @Test void invalidInputsAreRejectedRatherThanAppendedAsSql() {
        var service=new SnsService(new CapturingJdbc());
        assertThrows(ResponseStatusException.class,
                ()->service.searchAdvanced("",null,BigDecimal.TEN,BigDecimal.ONE,
                        "","",null,null,"NEWEST",0,10));
        assertThrows(ResponseStatusException.class,
                ()->service.searchAdvanced("",null,null,null,
                        "","",null,null,"DROP TABLE",0,10));
    }
}
