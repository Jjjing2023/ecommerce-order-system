package com.jill.ecommerce.order.inventory;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class InventoryClient {

    static final String API_KEY_HEADER = "X-Internal-Api-Key";

    private final RestClient restClient;
    private final String apiKey;

    public InventoryClient(RestClient inventoryRestClient, @Value("${internal.api-key}") String apiKey) {
        this.restClient = inventoryRestClient;
        this.apiKey = apiKey;
    }

    public List<ReservedItem> reserve(UUID orderId, List<ReserveItem> items) {
        try {
            return restClient.post()
                    .uri("/internal/reservations")
                    .header(API_KEY_HEADER, apiKey)
                    .body(new ReserveRequest(orderId, items))
                    .retrieve()
                    .body(ReservationResponse.class)
                    .items();
        } catch (HttpClientErrorException.Conflict e) {
            throw new ReservationRejectedException(e.getResponseBodyAs(ProblemDetail.class).getDetail());
        } catch (RestClientException e) {
            throw new InventoryUnavailableException(e);
        }
    }

}
