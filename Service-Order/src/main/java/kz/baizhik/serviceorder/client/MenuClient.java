package kz.baizhik.serviceorder.client;


import kz.baizhik.serviceorder.exceptions.DrinkNotFoundException;
import kz.baizhik.serviceorder.exceptions.MenuServiceUnavailableException;
import kz.baizhik.serviceorder.model.dto.DrinkDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
public class MenuClient {

    private final RestClient menuRestClient;

    public DrinkDTO getDrink(Long id) {
        try {
            DrinkDTO drink = menuRestClient.get()
                    .uri("/menu/{id}", id)
                    .retrieve()
                    .body(DrinkDTO.class);
            if (drink == null) {
                throw new DrinkNotFoundException(id);
            }
            return drink;
        } catch (HttpClientErrorException.NotFound e) {
            throw new DrinkNotFoundException(id);
        } catch (RestClientException e) {
            throw new MenuServiceUnavailableException(e);
        }
    }

}
