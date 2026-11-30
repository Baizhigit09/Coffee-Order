package kz.baizhik.serviceorder.service.impl;

import jakarta.transaction.Transactional;
import kz.baizhik.serviceorder.client.MenuClient;
import kz.baizhik.serviceorder.exceptions.DrinkNotAvailableException;
import kz.baizhik.serviceorder.exceptions.InvalidStatusTransitionException;
import kz.baizhik.serviceorder.exceptions.OrderNotFoundException;
import kz.baizhik.serviceorder.mappers.OrderMapper;
import kz.baizhik.serviceorder.model.dto.*;
import kz.baizhik.serviceorder.model.emun.OrderStatus;
import kz.baizhik.serviceorder.model.entities.Order;
import kz.baizhik.serviceorder.model.entities.OrderItem;
import kz.baizhik.serviceorder.repositories.OrderRepository;
import kz.baizhik.serviceorder.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderRepository orderRepository;
    private final MenuClient menuClient;
    private final OrderMapper mapper;

    @Override
    @Transactional
    public OrderResponseDTO create(Long userId, OrderRequestDTO request) {
        Map<Long, Integer> quantities = new LinkedHashMap<>();
        for (OrderItemRequestDto item : request.items()) {
            quantities.merge(item.drinkId(), item.quantity(), Integer::sum);
        }
        Order order = new Order();
        order.setUserId(userId);
        order.setStatus(OrderStatus.CREATED);
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : quantities.entrySet()) {
            DrinkDTO drink = menuClient.getDrink(entry.getKey());
            if (!drink.available()) {
                throw new DrinkNotAvailableException(drink.name());
            }
            OrderItem item = new OrderItem();
            item.setDrinkId(drink.id());
            item.setDrinkName(drink.name());
            item.setUnitPrice(drink.price());
            item.setQuantity(entry.getValue());
            order.addItem(item);
            total = total.add(drink.price().multiply(BigDecimal.valueOf(entry.getValue())));
        }
        order.setTotalPrice(total);
        return mapper.toResponse(orderRepository.save(order));

    }


    @Override
    @Transactional
    public PageResponseDTO<OrderResponseDTO> getMyOrders(Long userId, Pageable pageable) {
        Page<Order> page = orderRepository.findByUserId(userId, pageable);
        return PageResponseDTO.from(page.map(mapper::toResponse));
    }



    @Override
    @Transactional
    public OrderResponseDTO getById(Long id, Long userId, boolean admin) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));

        if (!admin && !order.getUserId().equals(userId)) {
            throw new OrderNotFoundException(id);
        }
        return mapper.toResponse(order);
    }

    @Override
    @Transactional
    public OrderResponseDTO updateStatus(Long id, OrderStatus newStatus) {
        Order order = orderRepository.findById(id)
                .orElseThrow(() -> new OrderNotFoundException(id));

        validateTransition(order.getStatus(), newStatus);
        order.setStatus(newStatus);
        return mapper.toResponse(order);
    }

    private void validateTransition(OrderStatus from, OrderStatus to) {
        boolean allowed = switch (from) {
            case CREATED -> to == OrderStatus.PAID || to == OrderStatus.CANCELED;
            case PAID -> to == OrderStatus.PREPARING || to == OrderStatus.CANCELED;
            case PREPARING -> to == OrderStatus.READY;
            case READY -> to == OrderStatus.DONE;
            case DONE, CANCELED -> false;

        };
        if (!allowed) {
            throw new InvalidStatusTransitionException(from, to);
        }
    }
}
