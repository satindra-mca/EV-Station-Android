package com.example.ev_station.repository;

import android.content.Context;

import com.example.ev_station.api.ApiClient;
import com.example.ev_station.api.BookingApi;
import com.example.ev_station.model.request.BookingRequest;
import com.example.ev_station.model.request.PaymentRequest;
import com.example.ev_station.model.response.BookingPreviewResponse;
import com.example.ev_station.model.response.BookingResponse;

import retrofit2.Call;

import com.example.ev_station.model.request.BookingCancellationRequest;
import com.example.ev_station.model.response.BookingHistoryResponse;

import java.util.List;

/**
 * Repository responsible for booking data operations.
 */
public class BookingRepository {

    private final BookingApi bookingApi;

    public BookingRepository(Context context) {

        bookingApi = ApiClient
                .getClient(context.getApplicationContext())
                .create(BookingApi.class);
    }

    /**
     * Retrieves slot availability and estimated charges.
     */
    public Call<BookingPreviewResponse> previewBooking(
            BookingRequest request) {

        return bookingApi.previewBooking(request);
    }

    /**
     * Creates a pending booking.
     */
    public Call<BookingResponse> createBooking(
            BookingRequest request) {

        return bookingApi.createBooking(request);
    }

    /**
     * Confirms a simulated advance payment.
     */
    public Call<BookingResponse> confirmPayment(
            Long bookingId,
            PaymentRequest request) {

        return bookingApi.confirmPayment(
                bookingId,
                request
        );
    }

    /**
     * Retrieves the authenticated user's booking history.
     */
    public Call<List<BookingHistoryResponse>> getMyBookings() {

        return bookingApi.getMyBookings();
    }

    /**
     * Retrieves detailed information for a booking.
     */
    public Call<BookingHistoryResponse> getBookingById(
            Long bookingId) {

        return bookingApi.getBookingById(bookingId);
    }

    /**
     * Cancels a booking using the backend cancellation API.
     */
    public Call<BookingResponse> cancelBooking(
            Long bookingId,
            BookingCancellationRequest request) {

        return bookingApi.cancelBooking(
                bookingId,
                request
        );
    }

}