package kz.baizhik.serviceorder.mappers;

import kz.baizhik.serviceorder.model.dto.OrderItemResponseDTO;
import kz.baizhik.serviceorder.model.dto.OrderResponseDTO;
import kz.baizhik.serviceorder.model.entities.Order;
import kz.baizhik.serviceorder.model.entities.OrderItem;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class OrderMapper {
    public OrderResponseDTO toResponse(Order order) {
        List<OrderItemResponseDTO> items = order.getItems().stream()
                .map(this::toItemResponse)
                .toList();
        return new OrderResponseDTO(
                order.getId(),
                order.getUserId(),
                order.getStatus(),
                order.getTotalPrice(),
                order.getCreatedAt(),
                items
        );
    }

    public OrderItemResponseDTO toItemResponse(OrderItem orderItem) {
        BigDecimal lineTotal = orderItem.getUnitPrice()
                .multiply(BigDecimal.valueOf(orderItem.getQuantity()));
        return new OrderItemResponseDTO(
                orderItem.getDrinkId(),
                orderItem.getDrinkName(),
                orderItem.getUnitPrice(),
                orderItem.getQuantity(),
                lineTotal
        );
    }
}
