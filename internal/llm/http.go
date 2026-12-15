package llm

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"net/http"
	"slices"
	"strconv"
	"time"
)

// APIError is an error answer of a provider.
type APIError struct {
	Provider string
	Status   int    // the HTTP status, e.g. 400 or 529
	Type     string // the provider's error type, e.g. "invalid_request_error"
	Message  string
}

func (e *APIError) Error() string {
	return fmt.Sprintf("%s: %d %s: %s", e.Provider, e.Status, e.Type, e.Message)
}

// httpClient waits long enough for a long answer of a large model.
var httpClient = &http.Client{Timeout: 10 * time.Minute}

// retryStatuses mean the provider is busy or had a passing problem; the
// same request may work a little later. 529 is Anthropic's "overloaded".
var retryStatuses = []int{408, 429, 500, 502, 503, 504, 529}

// retryWaits are the waits before the second, third and fourth attempt.
var retryWaits = []time.Duration{2 * time.Second, 8 * time.Second, 30 * time.Second}

// PostJSON sends body as JSON to url and reads the JSON answer into
// answer. A busy provider is asked again after a wait (Retry-After when
// it sends one); an error answer becomes an *APIError.
func PostJSON(ctx context.Context, provider, url string, headers map[string]string, body any, answer any) error {
	payload, err := json.Marshal(body)
	if err != nil {
		return fmt.Errorf("%s: the request cannot be written as JSON: %w", provider, err)
	}
	for attempt := 0; ; attempt++ {
		started := time.Now()
		status, wait, content, err := post(ctx, provider, url, headers, payload, answer)
		exchange := Exchange{Provider: provider, URL: url, Attempt: attempt + 1, Status: status,
			Request: payload, Response: content, Started: started, Duration: time.Since(started)}
		if err != nil {
			exchange.Error = err.Error()
		}
		report(ctx, exchange)
		if err == nil {
			return nil
		}
		// A busy provider, or a broken connection (status 0: no complete
		// answer, e.g. "tls: bad record MAC"), may work a moment later.
		brokenConnection := status == 0 && ctx.Err() == nil
		if !(slices.Contains(retryStatuses, status) || brokenConnection) || attempt == len(retryWaits) {
			return err
		}
		if wait == 0 {
			wait = retryWaits[attempt]
		}
		select {
		case <-ctx.Done():
			return ctx.Err()
		case <-time.After(wait):
		}
	}
}

// post makes one attempt. It returns the HTTP status (0 when there was no
// answer), the wait the provider asked for in Retry-After, and the body of
// the answer.
func post(ctx context.Context, provider, url string, headers map[string]string, payload []byte, answer any) (int, time.Duration, []byte, error) {
	request, err := http.NewRequestWithContext(ctx, http.MethodPost, url, bytes.NewReader(payload))
	if err != nil {
		return 0, 0, nil, fmt.Errorf("%s: %w", provider, err)
	}
	request.Header.Set("Content-Type", "application/json")
	for name, value := range headers {
		request.Header.Set(name, value)
	}
	response, err := httpClient.Do(request)
	if err != nil {
		return 0, 0, nil, fmt.Errorf("%s: %w", provider, err)
	}
	defer response.Body.Close()
	content, err := io.ReadAll(response.Body)
	if err != nil {
		// The connection broke during the answer: status 0, like no answer,
		// so the request is sent again.
		return 0, 0, content, fmt.Errorf("%s: the answer cannot be read: %w", provider, err)
	}

	if response.StatusCode != http.StatusOK {
		apiError := &APIError{Provider: provider, Status: response.StatusCode, Message: string(content)}
		var errorAnswer struct {
			Error struct {
				Type    string `json:"type"`
				Message string `json:"message"`
			} `json:"error"`
		}
		if json.Unmarshal(content, &errorAnswer) == nil && errorAnswer.Error.Message != "" {
			apiError.Type = errorAnswer.Error.Type
			apiError.Message = errorAnswer.Error.Message
		}
		var wait time.Duration
		if seconds, err := strconv.Atoi(response.Header.Get("Retry-After")); err == nil && seconds > 0 && seconds <= 60 {
			wait = time.Duration(seconds) * time.Second
		}
		return response.StatusCode, wait, content, apiError
	}
	if err := json.Unmarshal(content, answer); err != nil {
		return response.StatusCode, 0, content, fmt.Errorf("%s: the answer is not the expected JSON: %w", provider, err)
	}
	return response.StatusCode, 0, content, nil
}
