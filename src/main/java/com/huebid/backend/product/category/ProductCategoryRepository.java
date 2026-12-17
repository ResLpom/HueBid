package com.huebid.backend.product.category;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ProductCategoryRepository {
    private final JdbcTemplate jdbc;

    public ProductCategoryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns active categories under the two V13 asset-code roots only. */
    public List<ProductCategoryOption> findActiveOptions() {
        String sql = """
                ;WITH CategoryTree AS
                (
                    SELECT c.MaDanhMuc, c.MaDanhMucCha, c.TenDanhMuc, c.MaTienTo,
                           CAST(c.TenDanhMuc AS NVARCHAR(800)) AS TenDayDu,
                           c.MaTienTo AS MaTienToGoc,
                           CAST(0 AS INT) AS Cap
                    FROM dbo.DANHMUCTAISAN c
                    WHERE c.MaDanhMucCha IS NULL
                      AND c.DangHoatDong = 1
                      AND c.MaTienTo IN ('10', '20')

                    UNION ALL

                    SELECT child.MaDanhMuc, child.MaDanhMucCha, child.TenDanhMuc,
                           child.MaTienTo,
                           CAST(parent.TenDayDu + N' / ' + child.TenDanhMuc AS NVARCHAR(800)),
                           parent.MaTienToGoc,
                           parent.Cap + 1
                    FROM dbo.DANHMUCTAISAN child
                    INNER JOIN CategoryTree parent
                        ON child.MaDanhMucCha = parent.MaDanhMuc
                    WHERE child.DangHoatDong = 1
                )
                SELECT MaDanhMuc, MaDanhMucCha, TenDanhMuc, TenDayDu, MaTienToGoc
                FROM CategoryTree
                ORDER BY CASE MaTienToGoc WHEN '10' THEN 1 WHEN '20' THEN 2 ELSE 9 END,
                         TenDayDu
                OPTION (MAXRECURSION 100)
                """;
        return jdbc.query(sql, (rs, row) -> new ProductCategoryOption(
                rs.getLong("MaDanhMuc"),
                (Long) rs.getObject("MaDanhMucCha"),
                rs.getString("TenDanhMuc"),
                rs.getString("TenDayDu"),
                rs.getString("MaTienToGoc")
        ));
    }
}
