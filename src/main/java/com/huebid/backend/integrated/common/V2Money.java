package com.huebid.backend.integrated.common;

import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public final class V2Money {
    private V2Money() {}
    public static BigDecimal positive(BigDecimal v) {
        if(v==null || v.scale()>0 && v.stripTrailingZeros().scale()>0 ||
                v.signum()<=0 || v.precision()>19)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Amount must be positive integer VND (DECIMAL(19,0))");
        return v.setScale(0);
    }
    public static BigDecimal nonNegative(BigDecimal v) {
        if(v==null || v.signum()<0 || v.stripTrailingZeros().scale()>0 || v.precision()>19)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid VND amount");
        return v.setScale(0);
    }
}
