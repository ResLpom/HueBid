package com.huebid.backend.product.service;

import com.huebid.backend.product.dto.ChiTietSanPhamCongKhaiDto;
import com.huebid.backend.product.dto.TrangSanPhamDto;
import com.huebid.backend.product.repository.SanPhamCongKhaiRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SanPhamCongKhaiService {
    private final SanPhamCongKhaiRepository repository;

    public SanPhamCongKhaiService(SanPhamCongKhaiRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public TrangSanPhamDto list(int page, int size) {
        if (page < 0 || page > 100000 || size < 1 || size > 50) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page phải trong khoảng 0..100000, size trong khoảng 1..50");
        }
        long total = repository.count();
        long offset = (long) page * size;
        return new TrangSanPhamDto(
                offset >= total ? java.util.List.of() : repository.list(offset, size),
                page, size, total,
                (total + size - 1) / size,
                total == 0 || offset >= total
        );
    }

    @Transactional(readOnly = true)
    public ChiTietSanPhamCongKhaiDto detail(long id) {
        if (id <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,
                    "Không tìm thấy tài sản được phép công khai");
        }
        return repository.detail(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Không tìm thấy tài sản được phép công khai"));
    }
}
