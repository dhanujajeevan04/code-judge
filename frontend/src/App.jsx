import { useEffect, useRef, useState } from 'react'

const API = 'http://localhost:8080'
const FINAL = [
  'ACCEPTED',
  'WRONG_ANSWER',
  'TIME_LIMIT_EXCEEDED',
  'RUNTIME_ERROR',
  'COMPILATION_ERROR',
  'INTERNAL_ERROR',
]

const STARTER = `public class Main {
    public static void main(String[] args) {
        java.util.Scanner s = new java.util.Scanner(System.in);
        // read the input and print the answer
    }
}`

function verdictColor(status) {
  if (status === 'ACCEPTED') return '#2ecc71'
  if (status === 'PENDING' || status === 'RUNNING') return '#f1c40f'
  return '#e74c3c'
}

export default function App() {
  const [problems, setProblems] = useState([])
  const [selected, setSelected] = useState(null)
  const [code, setCode] = useState(STARTER)
  const [submission, setSubmission] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const timer = useRef(null)

  useEffect(() => {
    fetch(`${API}/api/problems`)
        .then((res) => {
          if (!res.ok) throw new Error(`Server returned ${res.status}`)
          return res.json()
        })
        .then((list) => {
          setProblems(list)
          if (list.length > 0) setSelected(list[0])
        })
        .catch((e) => setError(e.message))
    return () => clearTimeout(timer.current)
  }, [])

  async function poll(id) {
    try {
      const res = await fetch(`${API}/api/submissions/${id}`)
      if (!res.ok) throw new Error(`Server returned ${res.status}`)
      const data = await res.json()
      setSubmission(data)
      if (FINAL.includes(data.status)) {
        setBusy(false)
      } else {
        timer.current = setTimeout(() => poll(id), 1000)
      }
    } catch (e) {
      setError(e.message)
      setBusy(false)
    }
  }

  async function submit() {
    if (!selected) return
    setError('')
    setBusy(true)
    setSubmission(null)
    try {
      const res = await fetch(`${API}/api/submissions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          problemId: selected.id,
          language: 'java',
          sourceCode: code,
        }),
      })
      if (!res.ok) throw new Error(`Server returned ${res.status}`)
      const data = await res.json()
      setSubmission(data)
      poll(data.id)
    } catch (e) {
      setError(e.message)
      setBusy(false)
    }
  }

  return (
      <div style={{ maxWidth: 760, margin: '32px auto', padding: '0 16px', textAlign: 'left' }}>
        <h1 style={{ textAlign: 'center' }}>Code Judge</h1>

        {error && <p style={{ color: 'crimson' }}>Error: {error}</p>}

        <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 16 }}>
          {problems.map((p) => (
              <button
                  key={p.id}
                  onClick={() => setSelected(p)}
                  style={{
                    padding: '6px 12px',
                    fontWeight: selected && selected.id === p.id ? 'bold' : 'normal',
                  }}
              >
                {p.title} ({p.difficulty})
              </button>
          ))}
        </div>

        {selected && (
            <>
              <h2>{selected.title}</h2>
              <p>{selected.description}</p>

              <textarea
                  value={code}
                  onChange={(e) => setCode(e.target.value)}
                  spellCheck={false}
                  rows={14}
                  style={{
                    width: '100%',
                    fontFamily: 'Consolas, monospace',
                    fontSize: 14,
                    padding: 12,
                    boxSizing: 'border-box',
                  }}
              />

              <button
                  onClick={submit}
                  disabled={busy}
                  style={{ marginTop: 12, padding: '8px 20px', fontSize: 16 }}
              >
                {busy ? 'Judging...' : 'Submit'}
              </button>
            </>
        )}

        {submission && (
            <p style={{ marginTop: 20, fontSize: 20 }}>
              Verdict:{' '}
              <strong style={{ color: verdictColor(submission.status) }}>
                {submission.status}
              </strong>
              {submission.runtimeMs != null && <span> ({submission.runtimeMs} ms)</span>}
            </p>
        )}
      </div>
  )
}