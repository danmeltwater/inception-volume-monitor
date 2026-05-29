package com.inception.volume.collector.validation;

import com.inception.volume.collector.client.MeltwaterSearchClient;
import com.inception.volume.collector.client.SearchRequest;
import com.inception.volume.collector.client.TooManyDocumentsException;
import com.inception.volume.collector.validation.ProviderValidationController.MediaTypeResult;
import com.inception.volume.collector.validation.ProviderValidationController.ProviderValidationRequest;
import com.inception.volume.collector.validation.ProviderValidationController.ProviderValidationResponse;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProviderValidationControllerTest {

    @Test
    void okWhenAnyMediaTypeReturnsDocs() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        when(client.countDocuments(any())).thenReturn(0L, 42L);

        var ctrl = new ProviderValidationController(client);
        ProviderValidationResponse res = ctrl.validate(
                new ProviderValidationRequest("ir", "social:instagram", List.of("sc", "cm")));

        assertThat(res.ok()).isTrue();
        assertThat(res.totalCount()).isEqualTo(42L);
        assertThat(res.mediaTypes())
                .extracting(MediaTypeResult::mediaType, MediaTypeResult::count, MediaTypeResult::exceedsLimit)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("sc", 0L, false),
                        org.assertj.core.groups.Tuple.tuple("cm", 42L, false));
        assertThat(res.error()).isNull();
    }

    @Test
    void notOkWhenEverythingZero() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        when(client.countDocuments(any())).thenReturn(0L);

        var ctrl = new ProviderValidationController(client);
        ProviderValidationResponse res = ctrl.validate(
                new ProviderValidationRequest("ir", "wrong:source", List.of("sc")));

        assertThat(res.ok()).isFalse();
        assertThat(res.totalCount()).isZero();
        assertThat(res.mediaTypes()).singleElement()
                .extracting(MediaTypeResult::count, MediaTypeResult::error)
                .containsExactly(0L, null);
    }

    @Test
    void tooManyDocumentsCountsAsExistsAndOk() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        when(client.countDocuments(any())).thenThrow(new TooManyDocumentsException("errorCode 2001"));

        var ctrl = new ProviderValidationController(client);
        ProviderValidationResponse res = ctrl.validate(
                new ProviderValidationRequest("ir", "social:facebook", List.of("sc")));

        assertThat(res.ok()).isTrue();
        assertThat(res.totalCount()).isZero();
        assertThat(res.mediaTypes()).singleElement()
                .extracting(MediaTypeResult::exceedsLimit, MediaTypeResult::error)
                .containsExactly(true, null);
    }

    @Test
    void recordsErrorForUnexpectedFailureAndSurfacesIt() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        when(client.countDocuments(any())).thenThrow(new RuntimeException("401 Unauthorized"));

        var ctrl = new ProviderValidationController(client);
        ProviderValidationResponse res = ctrl.validate(
                new ProviderValidationRequest("ir", "social:facebook", List.of("sc")));

        assertThat(res.ok()).isFalse();
        assertThat(res.mediaTypes()).singleElement()
                .extracting(MediaTypeResult::error)
                .satisfies(e -> assertThat((String) e).contains("401"));
        assertThat(res.error()).isNotNull();
    }

    @Test
    void queriesEachMediaTypeOnceWithCorrectFields() {
        MeltwaterSearchClient client = Mockito.mock(MeltwaterSearchClient.class);
        when(client.countDocuments(any())).thenReturn(1L);

        var ctrl = new ProviderValidationController(client);
        ctrl.validate(new ProviderValidationRequest("ir", "social:instagram", List.of("sc", "cm")));

        ArgumentCaptor<SearchRequest> cap = ArgumentCaptor.forClass(SearchRequest.class);
        verify(client, times(2)).countDocuments(cap.capture());
        assertThat(cap.getAllValues())
                .extracting(SearchRequest::providerType, SearchRequest::sourceId, SearchRequest::mediaType)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("ir", "social:instagram", "sc"),
                        org.assertj.core.groups.Tuple.tuple("ir", "social:instagram", "cm"));
    }
}
