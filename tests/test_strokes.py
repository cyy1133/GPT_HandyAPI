from handy_api.strokes import StrokePoint, StrokeSequence, generate_random_strokes


def test_generate_random_strokes_reproducible():
    sequence_a = generate_random_strokes(120, interval_ms=40)
    sequence_b = generate_random_strokes(120, interval_ms=40)
    assert sequence_a.points == sequence_b.points
    assert sequence_a.points[0].time_ms == 0
    assert sequence_a.points[-1].time_ms == 120
    assert len(sequence_a.points) == 4


def test_stroke_sequence_to_csv():
    sequence = StrokeSequence(points=[
        StrokePoint(time_ms=0, position=0.1),
        StrokePoint(time_ms=10, position=0.2),
    ])
    csv = sequence.to_csv().splitlines()
    assert csv[0] == "time,position"
    assert csv[1] == "0,0.1000"
    assert csv[2] == "10,0.2000"
