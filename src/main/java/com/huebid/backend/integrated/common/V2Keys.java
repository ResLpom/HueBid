package com.huebid.backend.integrated.common;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.function.Consumer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

public final class V2Keys {
    private V2Keys() {}
    /** SQL Server JDBC: PreparedStatement RETURN_GENERATED_KEYS, single-column IDENTITY. */
    public static long insert(JdbcTemplate jdbc, String sql, Consumer<PreparedStatement> binder) {
        KeyHolder keys = new GeneratedKeyHolder();
        jdbc.update(c -> {
            PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            binder.accept(ps);
            return ps;
        }, keys);
        if(keys.getKey()==null) throw new IllegalStateException("SQL Server did not return identity key");
        return keys.getKey().longValue();
    }
    public static void parameter(PreparedStatement ps,int idx,Object value){
        try { ps.setObject(idx,value); } catch(java.sql.SQLException e){ throw new IllegalStateException(e); }
    }
}
