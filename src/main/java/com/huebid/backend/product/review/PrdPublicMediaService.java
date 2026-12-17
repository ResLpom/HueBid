package com.huebid.backend.product.review;

import com.huebid.backend.product.draft.PrdApiException;
import com.huebid.backend.product.media.PrivateProductFileStore;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.nio.file.Files;
import java.nio.file.Path;

@Service
public class PrdPublicMediaService {
    public record PublicFile(Path path,String mime,long size) {}
    private final JdbcTemplate jdbc;
    private final PrivateProductFileStore store;
    public PrdPublicMediaService(JdbcTemplate jdbc,PrivateProductFileStore store) {
        this.jdbc=jdbc;this.store=store;
    }

    public PublicFile file(long assetId,long fileId) {
        String sql = """
                SELECT f.KhoaLuuTru,f.LoaiMIME
                FROM dbo.TEPTAISAN f
                JOIN dbo.TAISANDAUGIA t ON t.MaTaiSan=f.MaTaiSan
                JOIN dbo.YEUCAUDAUGIA y ON y.MaTaiSan=t.MaTaiSan
                JOIN dbo.DANHMUCTAISAN d ON d.MaDanhMuc=t.MaDanhMuc
                WHERE f.MaTepTaiSan=? AND f.MaTaiSan=?
                  AND f.CongKhai=1 AND t.CongKhai=1 AND d.DangHoatDong=1
                  AND y.TrangThaiYeuCau='APPROVED'
                  AND f.LoaiTep IN ('IMAGE','VIDEO')
                """;
        var rows=jdbc.query(sql,(rs,n)->new String[]{rs.getString(1),rs.getString(2)},fileId,assetId);
        if(rows.isEmpty()) throw new PrdApiException(HttpStatus.NOT_FOUND,"Khong tim thay tep cong khai");
        var row=rows.get(0);
        String mime=row[1];
        if(!"image/png".equals(mime)&&!"image/jpeg".equals(mime)
                &&!"image/webp".equals(mime)&&!"video/mp4".equals(mime))
            throw new PrdApiException(HttpStatus.NOT_FOUND,"Tep khong ho tro xem cong khai");
        Path file=store.authorizedPath(row[0]);
        try { return new PublicFile(file,mime,Files.size(file)); }
        catch(java.io.IOException ex) { throw new PrdApiException(HttpStatus.NOT_FOUND,"Khong doc duoc tep cong khai"); }
    }
}
