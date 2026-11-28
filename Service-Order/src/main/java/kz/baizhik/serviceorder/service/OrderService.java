package kz.baizhik.serviceorder.service;

import jakarta.transaction.Transactional;
import kz.baizhik.serviceorder.model.dto.OrderRequestDTO;
import kz.baizhik.serviceorder.model.dto.OrderResponseDTO;
import kz.baizhik.serviceorder.model.dto.PageResponseDTO;
import kz.baizhik.serviceorder.model.emun.OrderStatus;
import org.springframework.data.domain.Pageable;

public interface OrderService {
    OrderResponseDTO create(Long userId, OrderRequestDTO request);

    PageResponseDTO<OrderResponseDTO> getMyOrders(Long userId, Pageable pageable);

//    OrderResponseDTO getById(Long orderId);

    @Transactional
    OrderResponseDTO getById(Long id, Long userId, boolean admin);

    OrderResponseDTO updateStatus(Long orderId, OrderStatus newStatus);
}
