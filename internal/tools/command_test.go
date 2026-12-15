package tools

import "testing"

func TestLimitedBufferKeepsTheEnd(t *testing.T) {
	buffer := &limitedBuffer{limit: 5, keepLast: true}
	buffer.Write([]byte("abc"))
	buffer.Write([]byte("defgh"))
	if buffer.String() != "defgh" || !buffer.cut {
		t.Errorf("got %q cut=%v", buffer.String(), buffer.cut)
	}
}
