package com.huebid.backend.product;

import com.huebid.backend.product.repository.SanPhamCongKhaiRepository;
import com.huebid.backend.product.service.SanPhamCongKhaiService;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class SanPhamCongKhaiServiceTest {
    @Test void listEmpty() {
        var repo = mock(SanPhamCongKhaiRepository.class);
        when(repo.count()).thenReturn(0L);
        var result = new SanPhamCongKhaiService(repo).list(0, 12);
        assertTrue(result.empty());
        assertEquals(0, result.totalElements());
        verify(repo, never()).list(anyLong(), anyInt());
    }

    @Test void invalidPageAndSizeRejected() {
        var service = new SanPhamCongKhaiService(mock(SanPhamCongKhaiRepository.class));
        assertThrows(ResponseStatusException.class, () -> service.list(-1, 12));
        assertThrows(ResponseStatusException.class, () -> service.list(0, 0));
        assertThrows(ResponseStatusException.class, () -> service.list(0, 51));
    }

    @Test void nonPublicOrMissingAssetReturns404() {
        var repo = mock(SanPhamCongKhaiRepository.class);
        when(repo.detail(5L)).thenReturn(java.util.Optional.empty());
        var service = new SanPhamCongKhaiService(repo);
        assertThrows(ResponseStatusException.class, () -> service.detail(5));
    }
}
