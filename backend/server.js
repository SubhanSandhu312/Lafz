import app from './src/index.js'

const port = Number(process.env.PORT) || 8787
app.listen(port, () => console.log(`Lafz server on http://localhost:${port}`))
