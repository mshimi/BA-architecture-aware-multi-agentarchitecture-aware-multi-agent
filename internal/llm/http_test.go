package llm

import (
	"context"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"
)

func TestPostJSONAsksAgainWhenBusy(t *testing.T) {
	retryWaits = []time.Duration{time.Millisecond, time.Millisecond, time.Millisecond}
	attempts := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempts++
		if attempts < 3 {
			w.WriteHeader(529)
			w.Write([]byte(`{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}`))
			return
		}
		w.Write([]byte(`{"ok":true}`))
	}))
	defer server.Close()

	var answer struct{ OK bool }
	if err := PostJSON(context.Background(), "test", server.URL, nil, map[string]string{}, &answer); err != nil || !answer.OK || attempts != 3 {
		t.Errorf("got %v, ok=%v after %d attempts", err, answer.OK, attempts)
	}
}

func TestPostJSONGivesUp(t *testing.T) {
	retryWaits = []time.Duration{time.Millisecond, time.Millisecond}
	attempts := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempts++
		w.WriteHeader(http.StatusTooManyRequests)
		w.Write([]byte(`rate limited`))
	}))
	defer server.Close()

	err := PostJSON(context.Background(), "test", server.URL, nil, map[string]string{}, &struct{}{})
	apiError, ok := err.(*APIError)
	if !ok || apiError.Status != 429 || apiError.Message != "rate limited" || attempts != 3 {
		t.Errorf("got %v after %d attempts", err, attempts)
	}
}

func TestPostJSONDoesNotRepeatABadRequest(t *testing.T) {
	attempts := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempts++
		w.WriteHeader(http.StatusUnauthorized)
		w.Write([]byte(`{"error":{"type":"authentication_error","message":"invalid x-api-key"}}`))
	}))
	defer server.Close()

	err := PostJSON(context.Background(), "test", server.URL, nil, map[string]string{}, &struct{}{})
	if err == nil || err.Error() != "test: 401 authentication_error: invalid x-api-key" || attempts != 1 {
		t.Errorf("got %v after %d attempts", err, attempts)
	}
}

func TestUsageAdd(t *testing.T) {
	sum := Usage{InputTokens: 10, CachedTokens: 5, OutputTokens: 2}.Add(Usage{InputTokens: 1, CachedTokens: 1, OutputTokens: 1})
	if sum != (Usage{InputTokens: 11, CachedTokens: 6, OutputTokens: 3}) {
		t.Errorf("got %+v", sum)
	}
}

func TestPostJSONReportsEveryExchange(t *testing.T) {
	retryWaits = []time.Duration{time.Millisecond, time.Millisecond, time.Millisecond}
	attempts := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempts++
		if attempts == 1 {
			w.WriteHeader(529)
			w.Write([]byte(`{"error":{"type":"overloaded_error","message":"Overloaded"}}`))
			return
		}
		w.Write([]byte(`{"ok":true}`))
	}))
	defer server.Close()

	var exchanges []Exchange
	ctx := WithExchanges(context.Background(), func(exchange Exchange) { exchanges = append(exchanges, exchange) })
	ctx = WithTask(ctx, "T1")
	var answer struct{ OK bool }
	headers := map[string]string{"x-api-key": "secret-key"}
	if err := PostJSON(ctx, "test", server.URL, headers, map[string]string{"model": "m"}, &answer); err != nil {
		t.Fatal(err)
	}
	if len(exchanges) != 2 {
		t.Fatalf("%d exchanges, want 2 (the busy answer and the good one)", len(exchanges))
	}
	first, second := exchanges[0], exchanges[1]
	if first.Attempt != 1 || first.Status != 529 || first.Error == "" || second.Attempt != 2 || second.Status != 200 || second.Error != "" {
		t.Errorf("exchanges = %+v", exchanges)
	}
	if string(second.Request) != `{"model":"m"}` || string(second.Response) != `{"ok":true}` || second.Task != "T1" || second.Provider != "test" {
		t.Errorf("second exchange = %+v", second)
	}
	for _, exchange := range exchanges {
		if strings.Contains(string(exchange.Request)+string(exchange.Response)+exchange.URL, "secret-key") {
			t.Error("the API key must not be in an exchange")
		}
	}
}

func TestPostJSONWithoutObserver(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Write([]byte(`{"ok":true}`))
	}))
	defer server.Close()
	var answer struct{ OK bool }
	if err := PostJSON(WithTask(context.Background(), "T1"), "test", server.URL, nil, map[string]string{}, &answer); err != nil || !answer.OK {
		t.Errorf("got %v, ok=%v", err, answer.OK)
	}
}

func TestPostJSONAsksAgainAfterABrokenConnection(t *testing.T) {
	retryWaits = []time.Duration{time.Millisecond, time.Millisecond, time.Millisecond}
	attempts := 0
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		attempts++
		if attempts == 1 {
			// Cut the connection without an answer, like a broken network.
			connection, _, err := w.(http.Hijacker).Hijack()
			if err == nil {
				connection.Close()
			}
			return
		}
		w.Write([]byte(`{"ok":true}`))
	}))
	defer server.Close()

	var exchanges []Exchange
	ctx := WithExchanges(context.Background(), func(exchange Exchange) { exchanges = append(exchanges, exchange) })
	var answer struct{ OK bool }
	if err := PostJSON(ctx, "test", server.URL, nil, map[string]string{}, &answer); err != nil || !answer.OK || attempts != 2 {
		t.Fatalf("got %v, ok=%v after %d attempts", err, answer.OK, attempts)
	}
	if len(exchanges) != 2 || exchanges[0].Status != 0 || exchanges[0].Error == "" {
		t.Errorf("the broken attempt must be traced too: %+v", exchanges)
	}
}

func TestPostJSONDoesNotRetryWhenCancelled(t *testing.T) {
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Write([]byte(`{"ok":true}`))
	}))
	defer server.Close()
	ctx, cancel := context.WithCancel(context.Background())
	cancel()
	var answer struct{ OK bool }
	if err := PostJSON(ctx, "test", server.URL, nil, map[string]string{}, &answer); err == nil {
		t.Error("a cancelled request must fail at once")
	}
}
