package com.rbdip.bookstore.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.rbdip.bookstore.purchase.PurchaseHistory;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    private final ReviewRepository reviews = mock(ReviewRepository.class);
    private final PurchaseHistory purchases = mock(PurchaseHistory.class);
    private final ReviewService service = new ReviewService(reviews, purchases);

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void checksPurchasesThroughTheContractAndKeepsAcceptingReviews(boolean purchased) {
        when(purchases.hasPurchased(3L, "Anna Ivanova")).thenReturn(purchased);
        when(reviews.save(any(Review.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Review review = service.addReview(3L, "Anna Ivanova", 4, "Useful");

        verify(purchases).hasPurchased(3L, "Anna Ivanova");
        verify(reviews).save(review);
        assertThat(review.getProductId()).isEqualTo(3L);
        assertThat(review.getAuthorName()).isEqualTo("Anna Ivanova");
        assertThat(review.getRating()).isEqualTo(4);
        assertThat(review.getComment()).isEqualTo("Useful");
    }

    @Test
    void keepsAnonymousAuthorsAndMissingComments() {
        when(reviews.save(any(Review.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Review review = service.addReview(3L, null, 5, null);

        verify(purchases).hasPurchased(3L, null);
        assertThat(review.getAuthorName()).isEqualTo("anonymous");
        assertThat(review.getComment()).isNull();
    }

    @Test
    void listsOnlyReviewsOfTheRequestedProduct() {
        List<Review> expected = List.of(new Review(3L, "Anna", 4, "Useful"));
        when(reviews.findByProductId(3L)).thenReturn(expected);

        assertThat(service.listReviews(3L)).isSameAs(expected);
        verifyNoInteractions(purchases);
    }
}
