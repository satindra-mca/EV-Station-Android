package com.example.ev_station.api;

import com.example.ev_station.model.request.BookingRequest;
import com.example.ev_station.model.request.PaymentRequest;
import com.example.ev_station.model.response.BookingPreviewResponse;
import com.example.ev_station.model.response.BookingResponse;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.POST;
import retrofit2.http.Path;

import com.example.ev_station.model.request.BookingCancellationRequest;
import com.example.ev_station.model.response.BookingHistoryResponse;

import java.util.List;

import retrofit2.http.GET;

/**
 * Defines REST API endpoints for booking operations.
 */
public interface BookingApi {

    /**
     * Checks slot availability and estimated charges
     * without creating a booking.
     */
    @POST("api/bookings/preview")
    Call<BookingPreviewResponse> previewBooking(
            @Body BookingRequest request
    );

    /**
     * Creates a pending booking after server-side validation.
     */
    @POST("api/bookings")
    Call<BookingResponse> createBooking(
            @Body BookingRequest request
    );

    /**
     * Confirms a simulated advance payment.
     */
    @POST("api/bookings/{bookingId}/payment")
    Call<BookingResponse> confirmPayment(
            @Path("bookingId") Long bookingId,
            @Body PaymentRequest request
    );

    /**
     * Retrieves bookings belonging to the authenticated user.
     */
    @GET("api/bookings/my")
    Call<List<BookingHistoryResponse>> getMyBookings();

    /**
     * Retrieves details of a specific booking.
     */
    @GET("api/bookings/{bookingId}")
    Call<BookingHistoryResponse> getBookingById(
            @Path("bookingId") Long bookingId
    );

    /**
     * Cancels an existing booking and returns
     * the updated booking and refund information.
     */
    @POST("api/bookings/{bookingId}/cancel")
    Call<BookingResponse> cancelBooking(
            @Path("bookingId") Long bookingId,
            @Body BookingCancellationRequest request
    );

}