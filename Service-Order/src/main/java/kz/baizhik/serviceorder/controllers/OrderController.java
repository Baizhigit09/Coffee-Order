package kz.baizhik.serviceorder.controllers;


import jakarta.validation.Valid;
import kz.baizhik.serviceorder.model.dto.OrderRequestDTO;
import kz.baizhik.serviceorder.model.dto.OrderResponseDTO;
import kz.baizhik.serviceorder.model.dto.PageResponseDTO;
import kz.baizhik.serviceorder.model.dto.StatusUpdateRequestDTO;
import kz.baizhik.serviceorder.service.OrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    public ResponseEntity<OrderResponseDTO> create(@RequestHeader("X-User-Id") Long userId,
                                                   @Valid @RequestBody OrderRequestDTO request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orderService.create(userId, request));
    }

    @GetMapping("/my")
    public PageResponseDTO<OrderResponseDTO> getMyOrders(
            @RequestHeader("X-User-Id") Long userId,
            @PageableDefault(size = 10, sort = "id", direction = Sort.Direction.DESC) Pageable pageable) {
        return orderService.getMyOrders(userId, pageable);
    }

    @GetMapping("/{id}")
    public OrderResponseDTO getById(@PathVariable Long id,
                                    @RequestHeader("X-User-Id") Long userId,
                                    @RequestHeader("X-User-Role") String role
    ) {
        return orderService.getById(id, userId, "ADMIN".equals(role));
    }

    @PatchMapping("/{id}/status")
    public OrderResponseDTO update(@PathVariable Long id,
                                   @Valid @RequestBody StatusUpdateRequestDTO request) {
        return orderService.updateStatus(id, request.status());
    }

//    private boolean isAdmin(Authentication authentication) {
//        return authentication.getAuthorities().stream()
//                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
//    }

}
